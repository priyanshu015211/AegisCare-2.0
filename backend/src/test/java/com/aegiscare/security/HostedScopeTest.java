package com.aegiscare.security;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;

import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

// Test the hosted filter chain with the test datasource. The production main
// initializer independently rejects mixed profiles, covered in DeploymentPolicyTest.
@SpringBootTest
@ActiveProfiles({"staging", "test"})
@AutoConfigureMockMvc
class HostedScopeTest {
    @Autowired MockMvc mvc;

    @ParameterizedTest
    @ValueSource(strings = {"triage/sessions", "dashboard/summary", "coordination/queue",
            "coordination/summary", "emergency/high-risk", "emergency/reviews/search", "analytics/volume-trend"})
    void evenAdminCannotReadScoresOrRankedQueues(String path) throws Exception {
        mvc.perform(get("/api/v1/" + path).with(jwt().authorities(new SimpleGrantedAuthority("ROLE_ADMIN"))))
                .andExpect(status().isForbidden());
    }

    @ParameterizedTest
    @ValueSource(strings = {"ai/analyze", "voice/speak", "voice/transcribe"})
    void deniesAnalysisAndSpeechBeforeProcessingAnyBody(String path) throws Exception {
        mvc.perform(post("/api/v1/" + path).with(jwt().authorities(new SimpleGrantedAuthority("ROLE_CLINICIAN"))))
                .andExpect(status().isForbidden());
    }

    @Test
    void networkOperatorHasNoHostedAppointmentAccess() throws Exception {
        var admin = jwt().authorities(new SimpleGrantedAuthority("ROLE_ADMIN"));
        mvc.perform(get("/api/v1/coordination/appointments").with(admin)).andExpect(status().isForbidden());
        mvc.perform(post("/api/v1/coordination/appointments/history/search").with(admin)).andExpect(status().isForbidden());
    }

    @Test
    void preservesAccessChecksForRoutineEndpoints() throws Exception {
        mvc.perform(get("/api/v1/system/health")).andExpect(status().isOk());
        mvc.perform(get("/api/v1/coordination/doctors")).andExpect(status().isUnauthorized());
        mvc.perform(get("/api/v1/admin/users").with(jwt().authorities(new SimpleGrantedAuthority("ROLE_COORDINATOR"))))
                .andExpect(status().isForbidden());
    }
}
