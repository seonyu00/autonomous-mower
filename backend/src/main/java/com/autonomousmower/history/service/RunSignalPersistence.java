package com.autonomousmower.history.service;

import com.autonomousmower.history.dto.RunSignal;
import com.autonomousmower.history.entity.AutonomousRun;
import jakarta.persistence.EntityManager;
import jakarta.persistence.LockModeType;
import jakarta.persistence.PersistenceContext;
import com.autonomousmower.history.entity.StoredRunSignal;
import com.autonomousmower.history.repository.StoredRunSignalRepository;
import com.autonomousmower.history.repository.AutonomousRunRepository;
import com.autonomousmower.robot.repository.RobotRepository;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.time.Instant;
import java.util.*;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class RunSignalPersistence {
    @PersistenceContext
    private EntityManager em;
    private final StoredRunSignalRepository signals;
    private final AutonomousRunRepository runs;
    private final AutonomousRunService service;
    private final RobotRepository robots;
    private final ObjectMapper mapper;
    public RunSignalPersistence(StoredRunSignalRepository signals, AutonomousRunRepository runs,
            AutonomousRunService service, RobotRepository robots, ObjectMapper mapper) {
        this.signals=signals; this.runs=runs; this.service=service; this.robots=robots; this.mapper=mapper;
    }

    @Transactional
    public boolean persist(RunSignal input, Instant observedAt) throws java.io.IOException {
        if (robots.findById(input.robotId()).filter(r -> r.isEnabled()).isEmpty()) return false;
        // 같은 작업의 신호 중복 확인, 순번 배정, 종료 처리를 직렬화한다.
        var active = em.find(AutonomousRun.class, input.runId(), LockModeType.PESSIMISTIC_WRITE);
        var existing=signals.findById(input.id());
        if (existing.isPresent()) {
            if (!mapper.readValue(existing.get().getPayload(), RunSignal.class).equals(input)) {
                existing.get().markConflict(); return false;
            }
            return !existing.get().isConflict();
        }
        var stored=signals.save(new StoredRunSignal(input.id(), input.runId(), input.robotId(), observedAt,
                mapper.writeValueAsString(input)));
        if (active != null && active.getEndedAt() == null
                && (input.kind().equals("gps") || input.kind().equals("state"))) {
            if (!active.getRobotId().equals(input.robotId()) || input.signalAt().isBefore(active.getStartedAt())
                    || signals.hasConflictOrDifferentRobot(input.runId(), input.robotId())
                    || (input.kind().equals("state") && input.signalAt().isAfter(observedAt))) {
                stored.markConflict(); return false;
            }
            // 정상 수신은 기존 원본 전체를 다시 읽지 않고 새 입력만 반영한다.
            if (input.kind().equals("gps")) {
                if (!appendGps(active, input)) { stored.markConflict(); return false; }
            } else active.observe(input.signalAt(), observedAt, false);
            return true;
        }
        var records=signals.findByRunIdOrderByObservedAtAsc(input.runId());
        List<RunSignal> values=new ArrayList<>();
        Map<UUID, Instant> observed=new HashMap<>();
        for (var record:records) {
            if (record.isConflict() || !record.getRobotId().equals(input.robotId())) {
                stored.markConflict(); return false;
            }
            var value=mapper.readValue(record.getPayload(), RunSignal.class);
            values.add(value); observed.put(value.id(),record.getObservedAt());
        }
        var starts=values.stream().filter(s -> s.kind().equals("start")).toList();
        if (values.stream().anyMatch(s -> !s.kind().equals("gps") && s.signalAt().isAfter(observed.get(s.id())))) {
            stored.markConflict(); return false;
        }
        if (starts.isEmpty()) return true; // 다른 기록을 막지 않고 시작 신호를 기다린다.
        Instant start=starts.getFirst().signalAt();
        var ends=values.stream().filter(s -> s.kind().equals("end")).toList();
        Instant end=ends.isEmpty()?null:ends.getFirst().signalAt();
        if (starts.stream().anyMatch(s -> !s.signalAt().equals(start))
                || ends.stream().anyMatch(s -> !s.signalAt().equals(end))
                || values.stream().anyMatch(s -> s.signalAt().isBefore(start)
                    || (end!=null && s.signalAt().isAfter(end)))
                || (active != null && (!active.getRobotId().equals(input.robotId()) || !active.getStartedAt().equals(start)))) {
            stored.markConflict(); return false;
        }
        Map<Instant, GpsDistanceCalculator.Sample> positions=new HashMap<>();
        for (var s:values) if (s.kind().equals("gps")) {
            var sample = new GpsDistanceCalculator.Sample(s.signalAt(), s.latitude(), s.longitude());
            var prior=positions.putIfAbsent(s.signalAt(),sample);
            if (prior!=null && !prior.equals(sample)) {
                stored.markConflict(); return false;
            }
        }
        service.start(input.robotId(),input.runId(),start,observed.get(starts.getFirst().id()));
        if (!positions.isEmpty()) runs.findById(input.runId()).orElseThrow().addPositions(positions.values());
        // 원래 관측 순서를 보존하고 재처리 시각으로 30초 판정을 연장하지 않는다.
        for (var s:values) if (s.kind().equals("state") || s.kind().equals("end"))
            service.observe(input.robotId(),input.runId(),s.signalAt(),observed.get(s.id()),s.kind().equals("end"));
        return true;
    }

    private boolean appendGps(AutonomousRun run, RunSignal input) {
        // 같은 트랜잭션에서 이미 읽은 컬렉션은 JPA가 관리하는 상태와 일치시킨다.
        if (em.getEntityManagerFactory().getPersistenceUnitUtil().isLoaded(run, "positions")) {
            var sample = new GpsDistanceCalculator.Sample(input.signalAt(), input.latitude(), input.longitude());
            if (run.positionConflicts(sample)) return false;
            run.addPosition(sample);
            return true;
        }
        if (runs.appendPosition(input.runId(), input.signalAt(), input.latitude(), input.longitude()) == 0) {
            return runs.matchesPosition(input.runId(), input.signalAt(), input.latitude(), input.longitude());
        }
        // 직접 삽입도 이전 버전의 경로가 새 좌표를 덮어쓰지 못하도록 버전을 올린다.
        em.lock(run, LockModeType.PESSIMISTIC_FORCE_INCREMENT);
        return true;
    }
}
