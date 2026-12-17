package com.autonomousmower.history.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.when;
import java.time.*;
import java.util.UUID;
import com.autonomousmower.history.dto.RunSignal;
import com.autonomousmower.robot.repository.RobotRepository;
import com.autonomousmower.robot.entity.Robot;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.jdbc.AutoConfigureTestDatabase;
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

@DataJpaTest(showSql = false)
@AutoConfigureTestDatabase(replace=AutoConfigureTestDatabase.Replace.NONE)
@Import({AutonomousRunService.class, RunSignalPersistence.class, AutonomousRunDatabaseTest.Json.class,
        MowingAreaService.class, com.autonomousmower.workzone.service.GeoJsonPolygonMapper.class})
@Transactional(propagation=Propagation.NOT_SUPPORTED)
@EnabledIfEnvironmentVariable(named="RUN_TEST_JDBC_URL",matches="jdbc:postgresql://127\\.0\\.0\\.1:[0-9]+/mower_run_test")
@EnabledIfEnvironmentVariable(named="RUN_GPS_BENCHMARK", matches="true")
class GpsPerformanceTest {
    @DynamicPropertySource static void database(DynamicPropertyRegistry p) {
        p.add("spring.datasource.url",()->System.getenv("RUN_TEST_JDBC_URL"));
        p.add("spring.datasource.username",()->System.getenv("RUN_TEST_USER"));
        p.add("spring.datasource.password",()->System.getenv("RUN_TEST_PASSWORD"));
        p.add("spring.jpa.hibernate.ddl-auto",()->"validate");
    }
    @Autowired RunSignalPersistence persistence;
    @Autowired RobotRepository robots;
    @Autowired AutonomousRunService service;
    @Autowired JdbcTemplate jdbc;
    @MockBean Clock clock;

    // 전용 DB에서만 명시적으로 실행한다. 전체 적재 시간이 아니라 기존 경로에 대한 추가 비용을 잰다.
    @Test
    void measureGrowingRoute() throws Exception {
        var start = Instant.parse("2026-11-07T00:00:00Z");
        var id = UUID.randomUUID();
        String robot = "bench-" + id;
        robots.saveAndFlush(new Robot(robot, "test", LocalDateTime.now()));
        when(clock.instant()).thenReturn(start.plusSeconds(120000));
        try {
            assertThat(persistence.persist(new RunSignal(UUID.randomUUID(), id, robot, "start", start, null, null), start)).isTrue();
            int count = 0;
            for (int size : new int[]{300, 3600, 10000, 86400, 100000}) {
                jdbc.update("""
                    insert into autonomous_run_position(run_id, measured_at, latitude, longitude, position_index)
                    select ?, timestamptz '2026-11-07 00:00:00+00' + i * interval '1 second',
                           36.6, 127.4 + i * 0.000001, i - 1 from generate_series(?, ?) i
                    """, id, count + 1, size);
                jdbc.update("""
                    insert into stored_run_signal(id, run_id, robot_id, observed_at, payload)
                    select uuid, run_id, ?, measured_at, json_build_object('id',uuid,'runId',run_id,
                        'robotId',?::text,'kind','gps','signalAt',measured_at,'latitude',latitude,'longitude',longitude)::text
                    from (select gen_random_uuid() uuid, p.* from autonomous_run_position p
                          where run_id=? and position_index >= ?) rows_to_add
                    """, robot, robot, id, count);
                jdbc.execute("ANALYZE autonomous_run_position");
                jdbc.execute("ANALYZE stored_run_signal");
                long[] writes = new long[30];
                for (int i = -5; i < writes.length; i++) {
                    int n = size + i + 6;
                    var at = start.plusSeconds(n);
                    var signal = new RunSignal(UUID.randomUUID(), id, robot, "gps", at, 36.6, 127.4 + n * 0.000001);
                    long begin = System.nanoTime();
                    boolean saved = persistence.persist(signal, at);
                    if (i >= 0) writes[i] = System.nanoTime() - begin;
                    assertThat(saved).isTrue();
                }
                count = size + 35;
                assertThat(jdbc.queryForObject("select count(*) from autonomous_run_position where run_id=?", Integer.class, id))
                        .isEqualTo(count);
                report("append", size, writes);
                for (boolean outside : new boolean[]{true, false}) {
                    long[] reads = new long[7];
                    Instant to = outside ? start.minusSeconds(1) : null;
                    for (int i = -1; i < reads.length; i++) {
                        long begin = System.nanoTime();
                        var result = service.find(robot, null, to);
                        if (i >= 0) reads[i] = System.nanoTime() - begin;
                        if (outside) assertThat(result).isEmpty();
                        else assertThat(result.getFirst().routeSegments().getFirst().geometry().coordinates()).asList().hasSize(count);
                    }
                    report(outside ? "outside" : "replay", size, reads);
                }
            }
            var end = start.plusSeconds(count + 1);
            assertThat(persistence.persist(new RunSignal(UUID.randomUUID(), id, robot, "end", end, null, null), end)).isTrue();
            var completed = service.find(robot, null, null).getFirst();
            assertThat(completed.status()).isEqualTo("completed");
            assertThat(completed.routeSegments().getFirst().geometry().coordinates()).asList().hasSize(count);
        } finally {
            jdbc.update("delete from stored_run_signal where run_id=?", id);
            jdbc.update("delete from autonomous_run_position where run_id=?", id);
            jdbc.update("delete from autonomous_run where id=?", id);
            robots.deleteById(robot);
        }
    }

    private static void report(String operation, int size, long[] nanos) {
        java.util.Arrays.sort(nanos);
        System.out.printf(java.util.Locale.ROOT, "GPS_BENCH %s %d n=%d median_ms=%.3f p95_ms=%.3f%n",
                operation, size, nanos.length,
                (nanos[(nanos.length-1)/2] + nanos[nanos.length/2]) / 2_000_000.0,
                nanos[(int) Math.ceil(nanos.length * 0.95) - 1] / 1_000_000.0);
    }
}
