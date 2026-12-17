package com.autonomousmower.control.model;

import java.time.Duration;
import java.time.Instant;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import org.springframework.stereotype.Component;

@Component
public class ControlStateStore {

    private static final Duration DEFAULT_LOCK_TTL = Duration.ofMinutes(5);

    private final Map<String, MutableControlState> states = new ConcurrentHashMap<>();

    public MutableControlState stateFor(String robotId) {
        return states.computeIfAbsent(robotId, MutableControlState::new);
    }

    public boolean hasActiveLock(String adminId) {
        return states.values().stream().map(MutableControlState::snapshot)
                .anyMatch(snapshot -> "held".equals(snapshot.lockState()) && adminId.equals(snapshot.controlOwner()));
    }

    public static class MutableControlState {
        private final String robotId;
        private String lockState = "none";
        private String controlOwner;
        private String controlOwnerName;
        private String mode = "idle";
        private boolean emergency;
        private long lockVersion;
        private String autonomyCommandId;
        private long autonomyCommandVersion;
        private Instant autonomyBrowserDeadline;
        private boolean autonomyBrowserConfirmed;
        private Instant expiresAt;
        private String reason;
        private Instant updatedAt = Instant.now();
        private Instant lastCommandAt;
        private String lastArmId;
        private String lastPressId;
        private boolean stopIssuedForTimeout;

        MutableControlState(String robotId) {
            this.robotId = robotId;
        }

        public synchronized ControlLockSnapshot snapshot() {
            refreshExpiration(Instant.now());
            return snapshotWithoutRefresh();
        }

        public synchronized ControlLockSnapshot claim(String owner, String ownerName, String requestedMode, Instant now) {
            refreshExpiration(now);
            if ("held".equals(lockState) && !owner.equals(controlOwner)) {
                throw new com.autonomousmower.common.exception.BusinessException(
                        com.autonomousmower.common.exception.ErrorCode.CONTROL_OWNED_BY_OTHER_USER
                );
            }
            lockState = "held";
            controlOwner = owner;
            controlOwnerName = ownerName;
            mode = requestedMode;
            expiresAt = now.plus(DEFAULT_LOCK_TTL);
            reason = "claim-control";
            updatedAt = now;
            lockVersion++;
            return snapshotWithoutRefresh();
        }

        public synchronized ControlLockSnapshot release(String owner, Instant now) {
            refreshExpiration(now);
            requireOwner(owner);
            lockState = "none";
            controlOwner = null;
            controlOwnerName = null;
            mode = "idle";
            expiresAt = null;
            reason = "release-control";
            updatedAt = now;
            lockVersion++;
            return snapshotWithoutRefresh();
        }

        public synchronized ControlLockSnapshot takeover(String owner, String ownerName, String takeoverReason, Instant now) {
            refreshExpiration(now);
            lockState = "held";
            controlOwner = owner;
            controlOwnerName = ownerName;
            expiresAt = now.plus(DEFAULT_LOCK_TTL);
            reason = takeoverReason == null || takeoverReason.isBlank() ? "takeover-control" : takeoverReason;
            updatedAt = now;
            lockVersion++;
            return snapshotWithoutRefresh();
        }

        public synchronized ControlLockSnapshot changeMode(String owner, String requestedMode, Instant now) {
            refreshExpiration(now);
            requireOwner(owner);
            requireNotEmergency();
            mode = requestedMode;
            reason = "change-mode";
            updatedAt = now;
            lockVersion++;
            return snapshotWithoutRefresh();
        }

        public synchronized void recordAutonomyCommand(String commandId, Instant now) {
            autonomyCommandId = commandId;
            autonomyCommandVersion = lockVersion;
            autonomyBrowserDeadline = now.plusSeconds(3);
            autonomyBrowserConfirmed = false;
        }

        public synchronized boolean hasActiveAutonomy(Instant now) {
            refreshExpiration(now);
            return autonomyCommandId != null && hasAutonomyAuthority(autonomyCommandId, lockVersion, now);
        }

        public synchronized long autonomyAuthorityMillis(String commandId, long version, Instant now) {
            refreshExpiration(now);
            if (!hasAutonomyAuthority(commandId, version, now)) return 0;
            if (!autonomyBrowserConfirmed) return -1;
            return Math.min(4_000, Math.min(Duration.between(now, expiresAt).toMillis(),
                    Duration.between(now, autonomyBrowserDeadline).toMillis()));
        }

        public synchronized boolean renewAutonomyBrowser(String commandId, long version, String owner, Instant now) {
            refreshExpiration(now);
            if (!owner.equals(controlOwner) || !hasAutonomyAuthority(commandId, version, now)) return false;
            autonomyBrowserConfirmed = true;
            autonomyBrowserDeadline = now.plusSeconds(10);
            return true;
        }

        private boolean hasAutonomyAuthority(String commandId, long version, Instant now) {
            return "held".equals(lockState) && "autonomous".equals(mode) && !emergency
                    && lockVersion == version && autonomyCommandVersion == version
                    && commandId.equals(autonomyCommandId) && expiresAt != null
                    && autonomyBrowserDeadline != null && now.isBefore(autonomyBrowserDeadline);
        }

        public synchronized ControlLockSnapshot activateEmergency(String reason, Instant now) {
            emergency = true;
            mode = "emergency";
            this.reason = reason == null || reason.isBlank() ? "emergency-stop" : reason;
            updatedAt = now;
            lockVersion++;
            return snapshotWithoutRefresh();
        }

        public synchronized ControlLockSnapshot resetEmergency(
                String requester,
                boolean canTakeover,
                String reason,
                Instant now
        ) {
            if (!emergency) {
                throw new com.autonomousmower.common.exception.BusinessException(
                        com.autonomousmower.common.exception.ErrorCode.ROBOT_NOT_IN_EMERGENCY
                );
            }
            if (controlOwner != null && !controlOwner.equals(requester) && !canTakeover) {
                throw new com.autonomousmower.common.exception.BusinessException(
                        com.autonomousmower.common.exception.ErrorCode.CONTROL_OWNED_BY_OTHER_USER
                );
            }
            emergency = false;
            mode = "idle";
            this.reason = reason == null || reason.isBlank() ? "reset-after-emergency" : reason;
            updatedAt = now;
            lockVersion++;
            return snapshotWithoutRefresh();
        }

        public synchronized void recordCommand(Instant now) {
            recordCommand(now, null, null);
        }

        public synchronized void recordCommand(Instant now, String armId, String pressId) {
            lastCommandAt = now;
            lastArmId = armId;
            lastPressId = pressId;
            stopIssuedForTimeout = false;
        }

        public synchronized void recordStop(String armId, String pressId) {
            // 이전 누름의 늦은 정지가 현재 누름의 데드맨 감시를 해제하지 않게 한다.
            if (armId == null && pressId == null || armId != null && pressId != null
                    && armId.equals(lastArmId) && pressId.equals(lastPressId)) {
                lastCommandAt = null;
            }
        }

        public synchronized boolean shouldIssueDeadmanStop(Instant now, Duration timeout) {
            return lastCommandAt != null
                    && !stopIssuedForTimeout
                    && !now.isBefore(lastCommandAt.plus(timeout));
        }

        public synchronized void markDeadmanStopIssued(Instant now) {
            stopIssuedForTimeout = true;
            reason = "deadman-timeout";
            updatedAt = now;
        }

        public synchronized void requireOwner(String owner) {
            refreshExpiration(Instant.now());
            if (!"held".equals(lockState) || controlOwner == null) {
                throw new com.autonomousmower.common.exception.BusinessException(
                        com.autonomousmower.common.exception.ErrorCode.CONTROL_LOCK_NOT_HELD
                );
            }
            if (!controlOwner.equals(owner)) {
                throw new com.autonomousmower.common.exception.BusinessException(
                        com.autonomousmower.common.exception.ErrorCode.CONTROL_OWNED_BY_OTHER_USER
                );
            }
        }

        public synchronized void requireVersion(long expectedVersion) {
            refreshExpiration(Instant.now());
            if (lockVersion != expectedVersion) {
                throw new com.autonomousmower.common.exception.BusinessException(
                        com.autonomousmower.common.exception.ErrorCode.CONTROL_VERSION_CONFLICT
                );
            }
        }

        public synchronized void requireNotEmergency() {
            if (emergency) {
                throw new com.autonomousmower.common.exception.BusinessException(
                        com.autonomousmower.common.exception.ErrorCode.ROBOT_IN_EMERGENCY
                );
            }
        }

        private void refreshExpiration(Instant now) {
            if ("held".equals(lockState) && expiresAt != null && !expiresAt.isAfter(now)) {
                lockState = "expired";
                controlOwner = null;
                controlOwnerName = null;
                reason = "lock-expired";
                updatedAt = now;
                lockVersion++;
            }
        }

        private ControlLockSnapshot snapshotWithoutRefresh() {
            return new ControlLockSnapshot(
                    robotId,
                    lockState,
                    controlOwner,
                    controlOwnerName,
                    mode,
                    emergency,
                    lockVersion,
                    expiresAt,
                    reason,
                    updatedAt
            );
        }
    }
}
