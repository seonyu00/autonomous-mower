package com.autonomousmower.workzone.controller;

import com.autonomousmower.auth.security.*;
import com.autonomousmower.config.SecurityConfig;
import com.autonomousmower.workzone.dto.*;
import com.autonomousmower.workzone.service.CppPreviewService;
import com.autonomousmower.common.exception.*;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.web.servlet.MockMvc;
import static org.mockito.Mockito.*;
import static org.mockito.ArgumentMatchers.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@WebMvcTest(CppPreviewController.class)
@Import({SecurityConfig.class, JwtAuthenticationFilter.class, RestAuthenticationEntryPoint.class, RestAccessDeniedHandler.class})
@MockBean(com.autonomousmower.auth.service.EdgeWorkZoneTokenService.class)
class CppPreviewControllerTest {
    @Autowired MockMvc mvc;
    @MockBean CppPreviewService service;
    @MockBean com.autonomousmower.workzone.service.RoutePlanService plans;
    @MockBean JwtTokenProvider jwt;
    static final String URL = "/api/robots/R1/work-zone/cpp-preview";
    static final String INPUT = "{\"expectedVersion\":2,\"cellSizeM\":0.5}";
    static final String PLAN = "11111111-1111-4111-8111-111111111111";
    static final String PREPARATION = URL + "/plans/" + PLAN + "/preparation";
    static final String HASH = "a".repeat(64);

    @Test void preparationRequiresAuthentication() throws Exception {
        mvc.perform(post(PREPARATION).contentType(MediaType.APPLICATION_JSON).content("{\"sha256\":\"" + HASH + "\"}"))
                .andExpect(status().isUnauthorized());
        mvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get(PREPARATION)).andExpect(status().isUnauthorized());
        verifyNoInteractions(plans);
    }

    @Test @WithMockUser(authorities = "robots:read") void readOnlyAccountCannotReportPreparation() throws Exception {
        mvc.perform(post(PREPARATION).contentType(MediaType.APPLICATION_JSON).content("{\"sha256\":\"" + HASH + "\"}"))
                .andExpect(status().isForbidden());
        verifyNoInteractions(plans);
    }

    @Test @WithMockUser(authorities = {"robots:read", "control:write"}) void preparationReportUsesAuthenticatedAccountAndCanBeRead() throws Exception {
        var value = new com.autonomousmower.workzone.service.RoutePlanService.Preparation(java.util.UUID.fromString(PLAN), HASH, true,
                java.time.Instant.parse("2026-11-07T12:00:00Z"));
        when(plans.reportPreparation("R1", java.util.UUID.fromString(PLAN), HASH, "user")).thenReturn(value);
        when(plans.preparation("R1", java.util.UUID.fromString(PLAN))).thenReturn(value);
        mvc.perform(post(PREPARATION).contentType(MediaType.APPLICATION_JSON).content("{\"sha256\":\"" + HASH + "\"}"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.data.reported").value(true));
        mvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get(PREPARATION))
                .andExpect(status().isOk()).andExpect(jsonPath("$.data.planId").value(PLAN));
    }

    @Test @WithMockUser(authorities = "control:write") void malformedReportIsRejectedBeforeStorage() throws Exception {
        for (String body : List.of("{}", "{\"sha256\":\"wrong\"}")) {
            mvc.perform(post(PREPARATION).contentType(MediaType.APPLICATION_JSON).content(body)).andExpect(status().isBadRequest());
        }
        verifyNoInteractions(plans);
    }

    @Test void requiresAuthentication() throws Exception {
        mvc.perform(post(URL).contentType(MediaType.APPLICATION_JSON).content(INPUT)).andExpect(status().isUnauthorized());
        verifyNoInteractions(service);
    }
    @Test void planEndpointsRequireAuthentication() throws Exception {
        mvc.perform(post(URL + "/plans").contentType(MediaType.APPLICATION_JSON).content(INPUT)).andExpect(status().isUnauthorized());
        mvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get(URL + "/plans/11111111-1111-4111-8111-111111111111"))
                .andExpect(status().isUnauthorized());
        verifyNoInteractions(plans);
    }
    @Test @WithMockUser(authorities = "logs:read") void planEndpointsRequireRobotRead() throws Exception {
        mvc.perform(post(URL + "/plans").contentType(MediaType.APPLICATION_JSON).content(INPUT)).andExpect(status().isForbidden());
        mvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get(URL + "/plans/11111111-1111-4111-8111-111111111111"))
                .andExpect(status().isForbidden());
        verifyNoInteractions(plans);
    }
    @Test @WithMockUser(authorities = "logs:read") void requiresRobotReadPermission() throws Exception {
        mvc.perform(post(URL).contentType(MediaType.APPLICATION_JSON).content(INPUT)).andExpect(status().isForbidden());
        verifyNoInteractions(service);
    }
    @Test @WithMockUser(authorities = "robots:read") void returnsPreviewWithoutControlPermission() throws Exception {
        when(service.preview(eq("R1"), any())).thenReturn(new CppPreviewResponse("R1", 1L, 2, 0.5,
                10, 10, new CppPreviewResponse.Point(37, 127), List.of(new CppPreviewResponse.Point(37.0001, 127.0001))));
        mvc.perform(post(URL).contentType(MediaType.APPLICATION_JSON).content(INPUT)).andExpect(status().isOk())
                .andExpect(jsonPath("$.data.path[0].lat").value(37.0001))
                .andExpect(jsonPath("$.data.version").value(2));
    }
    @Test @WithMockUser(authorities = "robots:read") void validatesRequestBeforeInvokingCpp() throws Exception {
        for (String input : List.of("{}", "{\"expectedVersion\":2,\"cellSizeM\":0}",
                "{\"expectedVersion\":-1,\"cellSizeM\":0.5}", "{\"expectedVersion\":2,\"cellSizeM\":0.66}")) {
            mvc.perform(post(URL).contentType(MediaType.APPLICATION_JSON).content(input)).andExpect(status().isBadRequest());
        }
        verifyNoInteractions(service);
    }
    @Test @WithMockUser(authorities = "robots:read") void exposesOversizedGridAsInputError() throws Exception {
        when(service.preview(any(), any())).thenThrow(new BusinessException(ErrorCode.CPP_GRID_TOO_LARGE));
        mvc.perform(post(URL).contentType(MediaType.APPLICATION_JSON).content(INPUT))
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.error.code").value("CPP_GRID_TOO_LARGE"))
                .andExpect(jsonPath("$.error.message").value("구역 크기에 비해 격자가 큽니다. 격자 간격을 줄이세요."));
    }
    @Test @WithMockUser(authorities = "robots:read") void exposesTimeoutAsGatewayTimeout() throws Exception {
        when(service.preview(any(), any())).thenThrow(new BusinessException(ErrorCode.CPP_TIMEOUT));
        mvc.perform(post(URL).contentType(MediaType.APPLICATION_JSON).content(INPUT)).andExpect(status().isGatewayTimeout())
                .andExpect(jsonPath("$.error.code").value("CPP_TIMEOUT"));
    }
}
