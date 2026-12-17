package com.autonomousmower.control.service;

import com.autonomousmower.control.model.ControlStateStore;
import com.autonomousmower.mqtt.dto.MqttCommandPayload;
import com.autonomousmower.mqtt.service.MqttCommandPublisher;
import java.time.Duration;
import java.time.Instant;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;

@Service
public class DeadmanService {

    private static final Logger log = LoggerFactory.getLogger(DeadmanService.class);
    private static final Duration DEFAULT_TIMEOUT = Duration.ofMillis(500);

    private final ControlStateStore controlStateStore;
    private final MqttCommandPublisher mqttCommandPublisher;
    private final Set<String> trackedRobots = ConcurrentHashMap.newKeySet();

    public DeadmanService(
            ControlStateStore controlStateStore,
            MqttCommandPublisher mqttCommandPublisher
    ) {
        this.controlStateStore = controlStateStore;
        this.mqttCommandPublisher = mqttCommandPublisher;
    }

    public void recordCommand(String robotId, Instant commandAt) {
        recordCommand(robotId, commandAt, null, null);
    }

    public void recordCommand(String robotId, Instant commandAt, String armId, String pressId) {
        controlStateStore.stateFor(robotId).recordCommand(commandAt, armId, pressId);
        trackedRobots.add(robotId);
    }

    public void evaluateTimeouts() {
        Instant now = Instant.now();
        for (String robotId : trackedRobots) {
            try {
                evaluateTimeout(robotId, now, DEFAULT_TIMEOUT);
            } catch (RuntimeException failure) {
                // 다음 검사에서 같은 입력이 여전히 만료된 경우에만 다시 시도한다.
                log.error("데드맨 정지 처리 실패 robotId={} cause={}", robotId, failure.getClass().getSimpleName());
            }
        }
    }

    @Scheduled(fixedRate = 100)
    public void evaluateTimeoutsOnSchedule() {
        evaluateTimeouts();
    }

    public boolean evaluateTimeout(String robotId, Instant now, Duration timeout) {
        ControlStateStore.MutableControlState state = controlStateStore.stateFor(robotId);
        synchronized (state) {
            if (!state.shouldIssueDeadmanStop(now, timeout)) {
                return false;
            }
            mqttCommandPublisher.publishDeadmanStop(new MqttCommandPayload(
                    UUID.randomUUID().toString(),
                    robotId,
                    "stop",
                    null,
                    null,
                    null,
                    "system",
                    now,
                    "stop",
                    Map.of("reason", "deadman-timeout", "speed", 0)
            ));
            state.markDeadmanStopIssued(now);
            return true;
        }
    }
}
