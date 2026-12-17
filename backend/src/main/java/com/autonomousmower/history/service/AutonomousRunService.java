package com.autonomousmower.history.service;

import com.autonomousmower.history.dto.RunHistoryResponse;
import com.autonomousmower.history.dto.GeoJsonFeatureDto;
import com.autonomousmower.history.dto.GeometryDto;
import com.autonomousmower.history.dto.HistoryEventResponse;
import com.autonomousmower.history.entity.AutonomousRun;
import com.autonomousmower.history.repository.AutonomousRunRepository;
import com.autonomousmower.history.service.GpsDistanceCalculator.Sample;
import com.autonomousmower.robot.repository.RobotRepository;
import com.autonomousmower.robot.entity.Robot;
import com.autonomousmower.common.exception.BusinessException;
import com.autonomousmower.common.exception.ErrorCode;
import java.time.Instant;
import java.time.Duration;
import java.time.Clock;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.UUID;
import java.util.List;
import java.util.ArrayList;
import java.util.Map;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** 실제 장비 계약을 연결하기 전 검증된 입력을 받는 내부 서비스다. */
@Service
public class AutonomousRunService {
    private final AutonomousRunRepository runs;
    private final RobotRepository robots;
    private final Clock clock;
    @org.springframework.beans.factory.annotation.Autowired
    private com.autonomousmower.history.repository.StoredRunSignalRepository storedSignals;
    @org.springframework.beans.factory.annotation.Autowired
    private com.fasterxml.jackson.databind.ObjectMapper signalMapper;
    @org.springframework.beans.factory.annotation.Autowired
    private MowingAreaService mowingAreas;

    public AutonomousRunService(AutonomousRunRepository runs, RobotRepository robots, Clock clock) {
        this.runs = runs; this.robots = robots; this.clock = clock;
    }

    @Transactional
    public void start(String robotId, UUID id, Instant startedAt, Instant observedAt) {
        var robot = getRobot(robotId);
        if (!robot.isEnabled()) throw new IllegalArgumentException("비활성 로봇입니다.");
        var existing = runs.findById(id);
        if (existing.isPresent()) {
            var run = existing.get();
            if (!run.getRobotId().equals(robotId) || !run.getStartedAt().equals(startedAt.truncatedTo(java.time.temporal.ChronoUnit.MICROS)))
                throw new IllegalArgumentException("작업 식별자가 다른 시작 정보에 사용됐습니다.");
            return;
        }
        runs.save(new AutonomousRun(id, robotId, startedAt, observedAt));
    }

    @Transactional
    public void observe(String robotId, UUID id, Instant signalAt, Instant observedAt, boolean completed) {
        getRun(robotId, id).observe(signalAt, observedAt, completed);
    }

    @Transactional
    public void addPosition(String robotId, UUID id, Sample sample) {
        getRun(robotId, id).addPosition(sample);
    }

    private Robot getRobot(String robotId) {
        return robots.findById(robotId)
                .orElseThrow(() -> new BusinessException(ErrorCode.ROBOT_NOT_FOUND));
    }

    private AutonomousRun getRun(String robotId, UUID id) {
        var robot = getRobot(robotId);
        if (!robot.isEnabled()) throw new IllegalArgumentException("비활성 로봇입니다.");
        var run = runs.findById(id).orElseThrow(() -> new IllegalArgumentException("시작이 확인되지 않은 작업입니다."));
        if (!run.getRobotId().equals(robotId)) throw new IllegalArgumentException("작업의 로봇이 다릅니다.");
        return run;
    }

    @Transactional(readOnly = true)
    public List<RunHistoryResponse> find(String robotId, Instant from, Instant to) {
        getRobot(robotId);
        if (from != null && to != null && from.isAfter(to)) throw new IllegalArgumentException("조회 기간이 역전됐습니다.");
        // DB의 마이크로초 정밀도에서 JDBC 반올림으로 구간 밖의 작업이 포함되지 않게 한다.
        Instant lower = from == null ? null : from.plusNanos(999).truncatedTo(java.time.temporal.ChronoUnit.MICROS);
        Instant upper = to == null ? null : to.truncatedTo(java.time.temporal.ChronoUnit.MICROS);
        List<RunHistoryResponse> result = new ArrayList<>(runs.findOverlapping(robotId, lower, upper).stream()
                .map(this::response).toList());
        if (storedSignals != null) appendPending(result, robotId, from, to);
        return result;
    }

    private void appendPending(List<RunHistoryResponse> result, String robotId, Instant from, Instant to) {
        var grouped = storedSignals.findPendingOrConflicting(robotId).stream()
                .collect(java.util.stream.Collectors.groupingBy(com.autonomousmower.history.entity.StoredRunSignal::getRunId));
        for (var item : grouped.entrySet()) {
            var records = item.getValue();
            String id = "run-" + item.getKey();
            boolean conflict = records.stream().anyMatch(r -> r.isConflict());
            var existing = result.stream().filter(r -> r.id().equals(id)).findFirst();
            if (existing.isPresent() && !conflict) continue;
            if (runs.existsById(item.getKey()) && existing.isEmpty()) continue;
            Instant first = records.stream().map(r -> r.getObservedAt()).min(Instant::compareTo).orElseThrow();
            Instant last = records.stream().map(r -> r.getObservedAt()).max(Instant::compareTo).orElseThrow();
            if (existing.isEmpty() && ((from != null && last.isBefore(from)) || (to != null && first.isAfter(to)))) continue;
            if (existing.isPresent()) result.remove(existing.get());
            Instant ended = null;
            for (var record : records) {
                try {
                    var signal = signalMapper.readValue(record.getPayload(), com.autonomousmower.history.dto.RunSignal.class);
                    if (signal.kind().equals("end")) ended = signal.signalAt();
                } catch (java.io.IOException error) { throw new java.io.UncheckedIOException(error); }
            }
            String status = conflict ? "conflict" : Duration.between(first, clock.instant()).compareTo(Duration.ofHours(24)) >= 0
                    ? "start-unconfirmed" : "pending-start";
            // 시작이 확인되지 않은 기간은 작업 시간·거리로 추정하지 않는다.
            result.add(new RunHistoryResponse(id, robotId, null, ended, last, clock.instant(), status,
                    List.of(), null, false, true, null, List.of(), first));
        }
    }

    private RunHistoryResponse response(AutonomousRun run) {
        var samples = run.samples();
        var result = GpsDistanceCalculator.calculate(samples);
        List<GeoJsonFeatureDto> segments = new ArrayList<>();
        List<List<Double>> points = new ArrayList<>();
        Instant previous = null;
        for (Sample s : samples) {
            if (s.latitude() == null || (previous != null && Duration.between(previous, s.measuredAt()).compareTo(Duration.ofSeconds(3)) >= 0)) {
                appendSegment(segments, points); points = new ArrayList<>();
            }
            if (s.latitude() != null) points.add(List.of(s.longitude(), s.latitude()));
            previous = s.latitude() == null ? null : s.measuredAt();
        }
        appendSegment(segments, points);
        Instant checkedAt = clock.instant();
        String status = run.getEndedAt() != null ? "completed"
                : Duration.between(run.getLastObservedAt(), checkedAt).compareTo(Duration.ofSeconds(30)) >= 0
                ? "unconfirmed" : "running";
        var valid = samples.stream().filter(s -> s.latitude() != null).toList();
        boolean partial = result.hasGap() || run.getEndedAt() == null || valid.isEmpty()
                || valid.getFirst().measuredAt().isAfter(run.getStartedAt())
                || (run.getEndedAt() != null && valid.getLast().measuredAt().isBefore(run.getEndedAt()));
        List<HistoryEventResponse> events = new ArrayList<>();
        events.add(lifecycleEvent(run, "job-started", "자율주행 프로그램 시작 확인", run.getStartedAt()));
        if (run.getEndedAt() != null)
            events.add(lifecycleEvent(run, "job-completed", "자율주행 프로그램 종료 확인", run.getEndedAt()));
        return new RunHistoryResponse("run-" + run.getId(), run.getRobotId(), run.getStartedAt(), run.getEndedAt(),
                run.getLastObservedAt(), checkedAt, status, segments, result.distanceMeters(), result.hasGap(), partial, null, events, null,
                mowingAreas == null ? null : mowingAreas.estimate(run, checkedAt));
    }

    private HistoryEventResponse lifecycleEvent(AutonomousRun run, String type, String message, Instant at) {
        return new HistoryEventResponse(run.getId() + "-" + type, run.getRobotId(),
                LocalDateTime.ofInstant(at, ZoneOffset.UTC), "info", type, message, null);
    }

    private void appendSegment(List<GeoJsonFeatureDto> segments, List<List<Double>> points) {
        if (points.isEmpty()) return;
        segments.add(new GeoJsonFeatureDto("Feature", points.size() == 1
                ? new GeometryDto("Point", points.getFirst()) : GeometryDto.lineString(List.copyOf(points)), Map.of("srid", 4326)));
    }
}
