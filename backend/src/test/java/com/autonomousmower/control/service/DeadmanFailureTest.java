package com.autonomousmower.control.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.*;

import com.autonomousmower.control.model.ControlStateStore;
import com.autonomousmower.mqtt.service.MqttCommandPublisher;
import com.autonomousmower.mqtt.service.MqttTopicResolver;
import com.autonomousmower.mqtt.transport.MqttTransport;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.time.Duration;
import java.time.Instant;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

class DeadmanFailureTest {
    private final CommandExecutionService tracking = mock(CommandExecutionService.class);
    private final MqttTransport transport = mock(MqttTransport.class);
    private final DeadmanService service = new DeadmanService(new ControlStateStore(),
            new MqttCommandPublisher(transport, new MqttTopicResolver(),
                    new ObjectMapper().findAndRegisterModules(), tracking));
    private final Instant start = Instant.now().minusSeconds(2);
    private final Duration timeout = Duration.ofMillis(500);

    @Test
    void includesExactTimeoutOnlyOnce() throws Exception {
        service.recordCommand("A", start);
        assertThat(service.evaluateTimeout("A", start.plusMillis(499), timeout)).isFalse();
        assertThat(service.evaluateTimeout("A", start.plusMillis(500), timeout)).isTrue();
        service.evaluateTimeouts();
        var bytes = ArgumentCaptor.forClass(byte[].class);
        verify(transport).publish(eq("mowers/A/commands/stop"), bytes.capture(), eq(1), eq(false));
        var payload = new ObjectMapper().readTree(bytes.getValue());
        assertThat(payload.required("commandType").asText()).isEqualTo("stop");
        assertThat(payload.required("requestedBy").asText()).isEqualTo("system");
        var parameters = payload.required("parameters");
        assertThat(parameters.required("speed").intValue()).isZero();
        assertThat(parameters.required("reason").asText()).isEqualTo("deadman-timeout");
    }

    @Test
    void registrationFailureDoesNotBlockOtherRobotOrConsumeStop() {
        doThrow(new IllegalStateException()).doReturn(java.util.Optional.empty()).when(tracking).register(any());
        service.recordCommand("A", start);
        service.recordCommand("B", start);
        service.evaluateTimeouts();
        verify(transport).publish(any(), any(), eq(1), eq(false));
        service.evaluateTimeouts();
        service.evaluateTimeouts();
        verify(transport).publish(eq("mowers/A/commands/stop"), any(), eq(1), eq(false));
        verify(transport).publish(eq("mowers/B/commands/stop"), any(), eq(1), eq(false));
        verify(tracking, times(2)).markSent(any());
    }

    @Test
    void transportFailureRetriesUntilSuccess() {
        failFirstSend();
        service.recordCommand("A", start);
        service.evaluateTimeouts();
        verify(tracking).markPublishFailed(any());
        service.evaluateTimeouts();
        service.evaluateTimeouts();
        verify(transport, times(2)).publish(any(), any(), eq(1), eq(false));
        verify(tracking).markSent(any());
    }

    @Test
    void repeatedFailuresIncludingFailureTrackingLeaveStopPending() {
        doThrow(new IllegalStateException()).doThrow(new IllegalStateException()).doNothing()
                .when(transport).publish(any(), any(), anyInt(), anyBoolean());
        doThrow(new IllegalStateException()).when(tracking).markPublishFailed(any());
        service.recordCommand("A", start);
        service.evaluateTimeouts();
        service.evaluateTimeouts();
        verify(tracking, never()).markSent(any());
        service.evaluateTimeouts();
        service.evaluateTimeouts();
        verify(transport, times(3)).publish(any(), any(), eq(1), eq(false));
        verify(tracking).markSent(any());
    }

    @Test
    void freshInputSupersedesFailedTimeout() {
        failFirstSend();
        service.recordCommand("A", start);
        service.evaluateTimeouts();
        Instant next = start.plusSeconds(2);
        service.recordCommand("A", next);
        assertThat(service.evaluateTimeout("A", next.plusMillis(499), timeout)).isFalse();
        assertThat(service.evaluateTimeout("A", next.plusMillis(500), timeout)).isTrue();
        verify(transport, times(2)).publish(any(), any(), eq(1), eq(false));
    }

    @Test
    void sentTrackingFailureDoesNotResend() {
        doThrow(new IllegalStateException()).when(tracking).markSent(any());
        service.recordCommand("A", start);
        service.evaluateTimeouts();
        service.evaluateTimeouts();
        verify(transport).publish(any(), any(), eq(1), eq(false));
    }

    private void failFirstSend() {
        doThrow(new IllegalStateException()).doNothing().when(transport)
                .publish(any(), any(), anyInt(), anyBoolean());
    }
}
