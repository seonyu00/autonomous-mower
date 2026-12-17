import { useZoneStore } from '../map/zoneStore';
import { httpClient } from '../../shared/api/httpClient';
import { ApiError } from '../../shared/api/errors';
import { env } from '../../shared/config/env';
import { useAuthStore } from '../auth/authStore';
import { hasPermission } from '../../shared/lib/permissions';
import { useControlStore } from './controlStore';
import { canControlRobot, canResetAfterEmergency, canSendEmergencyStop, canSendStopCommand } from './controlSelectors';
import type {
  ControlCommandResult,
  ControlCommandType,
  ControlMode,
  ManualCommand,
  ModeCommand,
  MowerAttachmentAction,
  MowerAttachmentCommand,
  StopCommand,
} from './types';

type ControlRequestBody = Record<string, unknown>;

export class ControlPrecheckError extends Error {
  readonly reasons: string[];

  constructor(reasons: string[]) {
    super(`제어 명령이 차단되었습니다: ${reasons.join(', ')}`);
    this.name = 'ControlPrecheckError';
    this.reasons = reasons;
  }
}

export async function claimControl(robotId: string) {
  requireControlPermission();
  useControlStore.getState().patchControlState(robotId, {
    lockState: 'requesting',
    commandError: null,
  });

  return requestControlCommand(robotId, 'claim-control', `/api/control/${robotId}/claim`, {});
}

export async function releaseControl(robotId: string) {
  const state = useControlStore.getState().getControlState(robotId);
  const user = useAuthStore.getState().user;

  requireControlPermission();

  if (state.controlOwner && user && state.controlOwner !== user.id) {
    throw new ControlPrecheckError(['control-owned-by-other-user']);
  }

  return requestControlCommand(robotId, 'release-control', `/api/control/${robotId}/release`, { lockVersion: state.lockVersion });
}

export async function takeoverControl(robotId: string) {
  requireTakeoverPermission();

  return requestControlCommand(robotId, 'takeover-control', `/api/control/${robotId}/takeover`, {});
}

export async function changeMode(robotId: string, mode: ControlMode) {
  requireCanControl(robotId);
  const sessionVersion = useAuthStore.getState().sessionVersion;
  const zones = useZoneStore.getState();
  const workZoneId = zones.zoneIdsByRobotId[robotId];
  const workZoneVersion = zones.versionsByRobotId[robotId];
  const zoneIdentity = workZoneId != null && workZoneVersion != null ? { workZoneId, workZoneVersion } : null;
  if (mode === 'autonomous' && (!zones.zonesByRobotId[robotId] || !zoneIdentity
      || zones.editingByRobotId[robotId] || zones.editingByRobotId[robotId + '::travel'])) {
    throw new ControlPrecheckError(['현재 작업 구역을 저장한 뒤 자율주행을 요청하세요.']);
  }
  const command: ModeCommand = {
    action: 'change-mode',
    robotId,
    mode,
    ...(mode === 'autonomous' ? zoneIdentity : {}),
    idempotencyKey: createIdempotencyKey('mode'),
    lockVersion: useControlStore.getState().getControlState(robotId).lockVersion,
  };
  useControlStore.getState().patchControlState(robotId, {
    lastCommandPayload: command,
  });

  const result = await requestControlCommand(robotId, 'change-mode', `/api/control/${robotId}/mode`, command);
  if (mode === 'autonomous' && result.accepted && !result.mock && result.commandId && result.lockVersion !== undefined
      && useAuthStore.getState().sessionVersion === sessionVersion) {
    keepAutonomy(robotId, result.commandId, result.lockVersion, sessionVersion);
  }
  return result;
}

function keepAutonomy(robotId: string, commandId: string, lockVersion: number, sessionVersion: number) {
  const path = `/api/control/${encodeURIComponent(robotId)}/autonomy-keepalive`;
  let stopped = false;
  let timer: number | undefined;
  let pending: AbortController | undefined;
  let retryUntil = performance.now() + 3000;
  const abortPending = () => pending?.abort();
  const stop = () => {
    stopped = true;
    window.clearTimeout(timer);
    pending?.abort();
    window.removeEventListener('pagehide', stop);
    window.removeEventListener('offline', abortPending);
  };
  const renew = async () => {
    const auth = useAuthStore.getState();
    const control = useControlStore.getState().getControlState(robotId);
    const event = control.lastCommandEvent;
    const rejected = event?.commandId === commandId
      && (event.status === 'rejected' || event.status === 'failed' || event.status === 'edge-timeout');
    // 장비 텔레메트리는 실제 모드를 보고한다. 승인된 AUTO의 변경은 제어권 버전으로 확인한다.
    if (stopped || performance.now() >= retryUntil
        || auth.sessionVersion !== sessionVersion || control.lockVersion !== lockVersion
        || control.controlOwner !== auth.user?.id || control.lockState !== 'held'
        || control.emergency || rejected) {
      stop();
      return;
    }
    const sentAt = performance.now();
    pending = new AbortController();
    const timeout = window.setTimeout(() => pending?.abort(), 1000);
    try {
      await httpClient.post(path, { commandId, lockVersion }, { signal: pending.signal });
      // 운영 서버의 기존 갱신 유효시간 안에서만 같은 요청을 다시 보낸다.
      retryUntil = sentAt + 6000;
      if (!stopped) timer = window.setTimeout(() => void renew(), 750);
    } catch (error) {
      if (!stopped && error instanceof ApiError && (error.kind === 'network' || error.kind === 'server')) {
        timer = window.setTimeout(() => void renew(), 250);
      } else {
        stop();
      }
    } finally {
      window.clearTimeout(timeout);
      pending = undefined;
    }
  };
  window.addEventListener('pagehide', stop);
  window.addEventListener('offline', abortPending);
  void renew();
}

export async function sendManualCommand(robotId: string, command: ManualCommand) {
  requireCanControl(robotId);
  const commandWithDefaults: ManualCommand = {
    ...command,
    idempotencyKey: command.idempotencyKey ?? createIdempotencyKey('manual'),
    lockVersion: command.lockVersion ?? useControlStore.getState().getControlState(robotId).lockVersion,
    clientSentAt: command.clientSentAt ?? new Date().toISOString(),
  };
  useControlStore.getState().recordManualInput(robotId);
  const visibleCommand = { ...commandWithDefaults };
  delete visibleCommand.challenge;
  useControlStore.getState().patchControlState(robotId, {
    lastCommandPayload: visibleCommand,
  });

  return requestControlCommand(robotId, 'manual-command', `/api/control/${robotId}/manual`, commandWithDefaults);
}

export async function requestManualChallenge(robotId: string, scope: Record<string, unknown>) {
  requireCanControl(robotId);
  return httpClient.post<{ challenge: string }>(`/api/control/${robotId}/manual/challenge`, {
    ...scope, lockVersion: useControlStore.getState().getControlState(robotId).lockVersion,
  });
}

export async function rearmManual(robotId: string, challenge?: string) {
  requireCanControl(robotId);
  return requestControlCommand(robotId, 'manual-rearm', `/api/control/${robotId}/manual/rearm`, {
    robotId,
    lockVersion: useControlStore.getState().getControlState(robotId).lockVersion,
    clientSentAt: new Date().toISOString(),
    challenge,
  });
}

export async function prepareManual(robotId: string, challenge: string) {
  requireCanControl(robotId);
  return requestControlCommand(robotId, 'manual-prepare', `/api/control/${robotId}/manual/prepare`, {
    robotId, challenge,
    lockVersion: useControlStore.getState().getControlState(robotId).lockVersion,
    clientSentAt: new Date().toISOString(),
  });
}

export async function sendStopCommand(robotId: string, options: { allowUnselected?: boolean; armId?: string; pressId?: string } = {}) {
  const eligibility = canSendStopCommand(robotId, options.allowUnselected);

  if (!eligibility.allowed) {
    throw new ControlPrecheckError(eligibility.reasons);
  }

  const command: StopCommand = {
    action: 'stop',
    robotId,
    direction: 'stop',
    speed: 0,
    idempotencyKey: createIdempotencyKey('stop'),
    lockVersion: useControlStore.getState().getControlState(robotId).lockVersion,
    ...(options.armId && options.pressId ? { armId: options.armId, pressId: options.pressId } : {}),
  };
  useControlStore.getState().patchControlState(robotId, {
    lastCommandPayload: command,
  });

  return requestControlCommand(robotId, 'stop', `/api/control/${robotId}/stop`, command);
}

export async function sendEmergencyStop(robotId: string) {
  const eligibility = canSendEmergencyStop(robotId);

  if (!eligibility.allowed) {
    throw new ControlPrecheckError(eligibility.reasons);
  }

  return requestControlCommand(robotId, 'emergency-stop', `/api/control/${robotId}/estop`, {});
}

export async function resetAfterEmergency(robotId: string) {
  const eligibility = canResetAfterEmergency(robotId);

  if (!eligibility.allowed) {
    throw new ControlPrecheckError(eligibility.reasons);
  }

  return requestControlCommand(robotId, 'reset-after-emergency', `/api/control/${robotId}/reset-after-emergency`, {});
}

export async function sendMowerAttachmentCommand(robotId: string, action: MowerAttachmentAction) {
  requireCanControl(robotId);
  const command: MowerAttachmentCommand = {
    action: 'mower-attachment',
    robotId,
    attachmentAction: action,
    idempotencyKey: createIdempotencyKey('attachment'),
    lockVersion: useControlStore.getState().getControlState(robotId).lockVersion,
  };
  useControlStore.getState().patchControlState(robotId, {
    lastCommandPayload: command,
  });

  return requestControlCommand(robotId, 'mower-attachment', `/api/control/${robotId}/attachment`, command);
}

function requireCanControl(robotId: string) {
  const eligibility = canControlRobot(robotId);

  if (!eligibility.allowed) {
    throw new ControlPrecheckError(eligibility.reasons);
  }
}

function requireControlPermission() {
  const { user, isAuthenticated } = useAuthStore.getState();

  if (!isAuthenticated || !user) {
    throw new ControlPrecheckError(['not-authenticated']);
  }

  if (!hasPermission(user.role, 'control:write')) {
    throw new ControlPrecheckError(['missing-control-permission']);
  }
}

function requireTakeoverPermission() {
  const { user, isAuthenticated } = useAuthStore.getState();

  if (!isAuthenticated || !user) {
    throw new ControlPrecheckError(['not-authenticated']);
  }

  if (!hasPermission(user.role, 'control:takeover')) {
    throw new ControlPrecheckError(['missing-takeover-permission']);
  }
}

async function requestControlCommand(
  robotId: string,
  commandType: ControlCommandType,
  path: string,
  body: ControlRequestBody,
): Promise<ControlCommandResult> {
  const sessionVersion = useAuthStore.getState().sessionVersion;
  const isCurrentSession = () => useAuthStore.getState().sessionVersion === sessionVersion;
  const requestedAt = new Date().toISOString();
  const pendingCommand = {
    id: createIdempotencyKey(`pending-${commandType}`),
    type: commandType,
    requestedAt,
  };

  useControlStore.getState().setPendingCommand(robotId, pendingCommand);
  useControlStore.getState().setCommandError(robotId, null);

  try {
    const requestBody = withCommandDefaults(commandType, body);

    if (import.meta.env.DEV && env.enableMockControl) {
      applyMockControlResult(robotId, commandType, body);

      return {
        accepted: true,
        robotId,
        commandType,
        requestedAt,
        lockVersion: useControlStore.getState().getControlState(robotId).lockVersion,
        mock: true,
      };
    }

    const result = await httpClient.post<ControlCommandResult>(path, requestBody);
    if (isCurrentSession()) applyBackendControlResult(robotId, result);
    return result;
  } catch (error) {
    if (isCurrentSession()) useControlStore.getState().setCommandError(robotId, error instanceof Error ? error.message : '제어 명령을 처리하지 못했습니다.');
    throw error;
  } finally {
    if (isCurrentSession() && useControlStore.getState().getControlState(robotId).pendingCommand?.id === pendingCommand.id) {
      useControlStore.getState().setPendingCommand(robotId, null);
    }
  }
}

function withCommandDefaults(commandType: ControlCommandType, body: ControlRequestBody): ControlRequestBody {
  const idempotencyKey = typeof body.idempotencyKey === 'string' ? body.idempotencyKey : createIdempotencyKey(commandType);

  if (commandType === 'claim-control') {
    return {
      idempotencyKey,
      requestedMode: 'manual',
      ...body,
    };
  }

  return {
    idempotencyKey,
    ...body,
  };
}

function applyBackendControlResult(robotId: string, result: ControlCommandResult) {
  const currentVersion = useControlStore.getState().getControlState(robotId).lockVersion;
  // 늦은 HTTP 응답이 새 소유권이나 버전을 되돌리지 않도록 한다.
  if (result.lockVersion === undefined || result.lockVersion < currentVersion) return;
  const patch = {
    lockVersion: result.lockVersion,
    ...(result.lockState ? { lockState: result.lockState } : {}),
    ...(result.controlOwner !== undefined ? { controlOwner: result.controlOwner } : {}),
    ...(result.lockState === 'none' ? { expiresAt: null } : {}),
    ...(result.mode ? { mode: result.mode } : {}),
    ...(result.emergency !== undefined ? { emergency: result.emergency } : {}),
  };

  useControlStore.getState().patchControlState(robotId, patch);
}

function createIdempotencyKey(prefix: string) {
  if (typeof crypto !== 'undefined' && 'randomUUID' in crypto) {
    return `${prefix}-${crypto.randomUUID()}`;
  }

  return `${prefix}-${Date.now()}-${Math.random().toString(36).slice(2)}`;
}

function applyMockControlResult(robotId: string, commandType: ControlCommandType, body: ControlRequestBody) {
  const user = useAuthStore.getState().user;
  if (['claim-control', 'takeover-control', 'release-control', 'change-mode', 'emergency-stop', 'reset-after-emergency'].includes(commandType)) {
    const state = useControlStore.getState().getControlState(robotId);
    useControlStore.getState().patchControlState(robotId, { lockVersion: state.lockVersion + 1 });
  }

  if (commandType === 'claim-control' || commandType === 'takeover-control') {
    useControlStore.getState().patchControlState(robotId, {
      lockState: 'held',
      controlOwner: user?.id ?? null,
    });
  }

  if (commandType === 'release-control') {
    useControlStore.getState().patchControlState(robotId, {
      lockState: 'none',
      controlOwner: null,
      manualActive: false,
    });
  }

  if (commandType === 'emergency-stop') {
    useControlStore.getState().patchControlState(robotId, {
      emergency: true,
      mode: 'emergency',
      manualActive: false,
    });
  }

  if (commandType === 'reset-after-emergency') {
    useControlStore.getState().patchControlState(robotId, {
      emergency: false,
      mode: 'idle',
      manualActive: false,
    });
  }

  if (commandType === 'stop') {
    useControlStore.getState().patchControlState(robotId, {
      manualActive: false,
      mode: 'idle',
    });
  }

  if (commandType === 'change-mode') {
    const mode = body.mode;

    if (mode === 'idle' || mode === 'manual' || mode === 'autonomous' || mode === 'home') {
      useControlStore.getState().patchControlState(robotId, {
        mode,
        manualActive: false,
      });
    }
  }
}
