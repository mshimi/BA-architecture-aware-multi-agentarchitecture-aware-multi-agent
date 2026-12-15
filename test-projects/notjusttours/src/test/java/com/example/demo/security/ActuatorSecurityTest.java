package com.example.demo.security;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.example.demo.iam.AuthenticatedUser;
import com.example.demo.iam.Role;
import com.example.demo.shared.inputs.Email;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.test.web.servlet.MockMvc;

/**
 * Locks in the management-surface security contract ({@code ActuatorSecurityConfig}): health (the
 * platform probes) is anonymous, everything else — metrics and especially the writable {@code loggers}
 * endpoint — requires ROLE_ADMIN. This chain is the only thing standing between the exposed endpoints and
 * the public internet (the {@code /api/**} chain does not match {@code /actuator/**}), so a regression
 * here is a leak, not a cosmetic bug.
 */
@SpringBootTest
@AutoConfigureMockMvc
class ActuatorSecurityTest {

    @Autowired
    MockMvc mockMvc;

    @Autowired
    TokenService tokenService;

    private String tokenFor(Role role) {
        return "Bearer " + tokenService.issue(new AuthenticatedUser(
                UUID.randomUUID(), new Email("user@example.com"), "User", role, null, false));
    }

    @Test
    void healthAndProbesAreAnonymous() throws Exception {
        mockMvc.perform(get("/actuator/health")).andExpect(status().isOk());
        mockMvc.perform(get("/actuator/health/liveness")).andExpect(status().isOk());
        mockMvc.perform(get("/actuator/health/readiness")).andExpect(status().isOk());
    }

    @Test
    void metricsAndLoggersRequireAnAdmin() throws Exception {
        mockMvc.perform(get("/actuator/prometheus")).andExpect(status().isUnauthorized());
        mockMvc.perform(get("/actuator/loggers")).andExpect(status().isUnauthorized());
        mockMvc.perform(get("/actuator/info")).andExpect(status().isUnauthorized());

        mockMvc.perform(get("/actuator/prometheus").header("Authorization", tokenFor(Role.ADMIN)))
                .andExpect(status().isOk());
        mockMvc.perform(get("/actuator/loggers").header("Authorization", tokenFor(Role.ADMIN)))
                .andExpect(status().isOk());

        // A signed-in non-admin is authenticated but still forbidden.
        mockMvc.perform(get("/actuator/prometheus").header("Authorization", tokenFor(Role.CUSTOMER)))
                .andExpect(status().isForbidden());
    }

    @Test
    void unexposedEndpointsStayDark() throws Exception {
        // env would leak the Stripe key and JWT key locations; it must not even exist for an admin.
        mockMvc.perform(get("/actuator/env").header("Authorization", tokenFor(Role.ADMIN)))
                .andExpect(status().isNotFound());
    }
}
