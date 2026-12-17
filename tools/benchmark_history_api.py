"""빈 로컬 PostGIS DB에서 격리된 관제 서버를 시작해 작업 이력 HTTP 조회를 측정한다."""
import concurrent.futures
import http.client
import json
import math
import multiprocessing
import os
import re
import secrets
import statistics
import subprocess
import tempfile
import threading
import time
import uuid
from collections import Counter
from pathlib import Path

import bcrypt
import psutil
import psycopg2

HOST = "127.0.0.1"
DATABASE = "mower_api_load_test"
POINTS = 3600
LEVELS = (1, 10, 50, 100)
ROBOT = "bench-history"
JAR = Path(__file__).resolve().parents[1] / "backend/build/libs"


def seed(db, run_id, password):
    hashed = bcrypt.hashpw(password.encode(), bcrypt.gensalt()).decode()
    with db, db.cursor() as cur:
        cur.execute("""
            insert into admin_account(admin_id,password_hash,role,created_at)
            select 'bench-' || i, %s, 'read-only', now() from generate_series(1,%s) i
        """, (hashed, max(LEVELS)))
        cur.execute("insert into robot(robot_id,model_name,created_at) values (%s,'test',now())", (ROBOT,))
        cur.execute("""
            insert into autonomous_run (id,robot_id,started_at,last_signal_at,last_observed_at,ended_at)
            values (%s,%s,'2026-11-07 00:00:00+00','2026-11-07 01:00:00+00',
                    '2026-11-07 01:00:00+00','2026-11-07 01:00:00+00')
        """, (run_id, ROBOT))
        cur.execute("""
            insert into autonomous_run_position(run_id,measured_at,latitude,longitude,position_index)
            select %s, timestamptz '2026-11-07 00:00:00+00' + i * interval '1 second',
                   36.6,127.4+i*0.000001,i-1 from generate_series(1,%s) i
        """, (run_id, POINTS))
        cur.execute("""
            insert into stored_run_signal(id,run_id,robot_id,observed_at,payload)
            select sid,run_id,%s,measured_at,json_build_object('id',sid,'runId',run_id,
                   'robotId',%s::text,'kind','gps','signalAt',measured_at,'latitude',latitude,
                   'longitude',longitude)::text
            from (select gen_random_uuid() sid,p.* from autonomous_run_position p where run_id=%s) s
        """, (ROBOT, ROBOT, run_id))
        cur.execute("analyze autonomous_run_position")
        cur.execute("analyze stored_run_signal")


def login(port, number, password):
    conn = http.client.HTTPConnection(HOST, port, timeout=15)
    try:
        body = json.dumps({"adminId": f"bench-{number}", "password": password})
        conn.request("POST", "/api/auth/login", body, {"Content-Type": "application/json"})
        response = conn.getresponse()
        if response.status != 200:
            raise RuntimeError(f"시험 계정 로그인 실패 HTTP {response.status}")
        return json.load(response)["data"]["accessToken"]
    finally:
        conn.close()


def cpu(process):
    usage = process.cpu_times()
    return usage.user + usage.system


def setup_client(ready, release, until):
    global prepared, begin_requests, shared_deadline
    prepared, begin_requests, shared_deadline = ready, release, until


def batch(port, tokens, run_id, full):
    path = "/api/history/runs?robotId=" + ROBOT
    if not full:
        path += "&to=2026-11-06T23:59:59Z"
    gate = threading.Barrier(len(tokens) + 1, timeout=40)
    client = psutil.Process()

    def worker(token):
        conn = http.client.HTTPConnection(HOST, port, timeout=15)
        headers = {"Authorization": "Bearer " + token}
        times, errors, sizes = [], Counter(), []
        try:
            gate.wait()
            while time.perf_counter() < deadline:
                begin = time.perf_counter()
                try:
                    conn.request("GET", path, headers=headers)
                    response = conn.getresponse()
                    body = response.read()
                    elapsed = time.perf_counter() - begin
                    if response.status != 200:
                        errors[str(response.status)] += 1
                        continue
                    rows = json.loads(body)["data"]
                    if full:
                        valid = (len(rows) == 1 and rows[0]["id"] == "run-" + run_id
                                 and rows[0]["status"] == "completed"
                                 and len(rows[0]["routeSegments"]) == 1
                                 and len(rows[0]["routeSegments"][0]["geometry"]["coordinates"]) == POINTS)
                    else:
                        valid = rows == []
                    if valid:
                        times.append(elapsed * 1000)
                        sizes.append(len(body))
                    else:
                        errors["content"] += 1
                except (OSError, http.client.HTTPException, ValueError, KeyError, TypeError, IndexError) as exc:
                    conn.close()
                    errors[type(exc).__name__] += 1
        finally:
            conn.close()
        return times, errors, sizes

    with concurrent.futures.ThreadPoolExecutor(max_workers=max(1, len(tokens))) as workers:
        futures = [workers.submit(worker, token) for token in tokens]
        while gate.n_waiting < len(tokens):
            if gate.broken or any(f.done() for f in futures):
                raise RuntimeError("동시 요청 준비 실패")
            time.sleep(0.005)
        prepared.wait()
        begin_requests.wait()
        deadline = shared_deadline.value
        initial = cpu(client)
        gate.wait()
    return [future.result() for future in futures], cpu(client) - initial, time.perf_counter()


def measure(clients, ready, release, until, processes, server, port, tokens, run_id, full, seconds):
    # 각 프로세스는 계정 일부를 맡는다. 스레드가 준비된 뒤 같은 시각에 부하를 시작한다.
    futures = [clients.submit(batch, port, tokens[i::processes], run_id, full)
               for i in range(processes)]
    ready.wait()
    initial = cpu(server)
    peak = server.memory_info().rss
    start = time.perf_counter()
    until.value = start + seconds
    release.wait()
    pending = futures
    while pending:
        _, pending = concurrent.futures.wait(pending, timeout=0.1)
        peak = max(peak, server.memory_info().rss)
    results = [future.result() for future in futures]
    duration = max(end for _, _, end in results) - start
    server_cpu = (cpu(server) - initial) / duration
    client_cpu = sum(used for _, used, _ in results) / duration
    samples, failures, lengths = [], Counter(), []
    for group, _, _ in results:
        for times, errors, sizes in group:
            samples.extend(times)
            failures.update(errors)
            lengths.extend(sizes)
    samples.sort()
    if not samples:
        raise RuntimeError(f"성공한 조회 없음 {failures}")
    return dict(case="route" if full else "empty", users=len(tokens), seconds=round(duration, 3),
                success=len(samples), errors=dict(failures), rps=round(len(samples)/duration, 2),
                median_ms=round(statistics.median(samples), 2),
                p95_ms=round(samples[math.ceil(len(samples)*0.95)-1], 2),
                p99_ms=round(samples[math.ceil(len(samples)*0.99)-1], 2),
                bytes_median=statistics.median(lengths), jvm_cores=round(server_cpu, 2),
                client_cores=round(client_cpu, 2), jvm_rss_mib=round(peak/1048576, 1))


def main(clients, ready, release, until, processes):
    jar, = JAR.glob("*-SNAPSHOT.jar")
    java = Path(os.environ["JAVA_HOME"]) / "bin" / ("java.exe" if os.name == "nt" else "java")
    db_port = int(os.environ["LOAD_DB_PORT"])
    password = os.environ["LOAD_DB_PASSWORD"]
    db = psycopg2.connect(host=HOST, dbname=DATABASE, port=db_port, user="postgres",
                          password=password, connect_timeout=5)
    with db, db.cursor() as cur:
        cur.execute("select to_regclass('public.flyway_schema_history'), to_regclass('public.robot')")
        if cur.fetchone() != (None, None):
            raise RuntimeError("전용 빈 DB만 사용하세요.")
    env = {k: v for k, v in os.environ.items() if k.upper() in
           {"SYSTEMROOT", "PATH", "TEMP", "TMP", "LANG", "JAVA_HOME"}}
    env.update(SPRING_DATASOURCE_URL=f"jdbc:postgresql://{HOST}:{db_port}/{DATABASE}",
               SPRING_DATASOURCE_USERNAME="postgres", SPRING_DATASOURCE_PASSWORD=password,
               JWT_SECRET=secrets.token_hex(32), MQTT_ENABLED="false", SERVER_PORT="0")
    with tempfile.TemporaryDirectory() as tmp:
        log = Path(tmp) / "server.log"
        with log.open("wb") as out:
            proc = subprocess.Popen([str(java), "-Xmx768m", "-jar", str(jar), "--server.address=" + HOST],
                                    cwd=tmp, env=env, stdout=out, stderr=subprocess.STDOUT)
        try:
            for _ in range(240):
                text = log.read_text(encoding="utf-8", errors="replace")
                match = re.search(r"Tomcat started on port (\d+)", text)
                if match and "Started " in text:
                    break
                if proc.poll() is not None:
                    raise RuntimeError("격리 서버 시작 실패")
                time.sleep(0.5)
            else:
                raise TimeoutError("격리 서버 시작 시간 초과")
            port = int(match[1])
            server = psutil.Process(proc.pid)
            run_id, credential = str(uuid.uuid4()), secrets.token_hex(16)
            seed(db, run_id, credential)
            db.close()
            tokens = [login(port, i, credential) for i in range(1, max(LEVELS)+1)]
            print(json.dumps(dict(accounts=len(tokens), points=POINTS, logical_cpu=psutil.cpu_count(), processes=processes)), flush=True)
            bad = False
            for full in (False, True):
                for level in LEVELS:
                    args = clients, ready, release, until, processes, server, port, tokens[:level], run_id, full
                    warmup = measure(*args, 2)
                    result = measure(*args, 10)
                    print(json.dumps(result), flush=True)
                    bad |= bool(result["errors"] or warmup["errors"])
            if bad:
                raise RuntimeError("예열 또는 측정 중 오류 발생")
        finally:
            db.close()
            proc.terminate()
            proc.wait(timeout=20)


if __name__ == "__main__":
    count = int(os.environ.get("LOAD_CLIENT_PROCESSES", "4"))
    if count not in (1, 4):
        raise ValueError("요청 생성기는 1개 또는 4개만 허용합니다.")
    ctx = multiprocessing.get_context("spawn")
    sync = ctx.Barrier(count + 1, timeout=60), ctx.Barrier(count + 1, timeout=60), ctx.Value("d", 0)
    with concurrent.futures.ProcessPoolExecutor(max_workers=count, mp_context=ctx,
                                               initializer=setup_client, initargs=sync) as pool:
        main(pool, *sync, count)
