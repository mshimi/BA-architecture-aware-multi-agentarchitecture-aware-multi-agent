package com.example.demo.security;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.web.servlet.MockMvc;

/**
 * The two security MEDs on the auth surface: the narrowed CSRF exemption (config-authz F5) and the
 * credential-endpoint rate limit (token-web W10).
 *
 * <p>Runs with {@code csrf-exempt-guest-bootstrap=false} — the secure setting, not the shipped default — because
 * the default exists only to avoid breaking a client that bootstraps before it holds an {@code XSRF-TOKEN} cookie.
 * The protection itself has to be tested, or flipping that property later would be an untested change.
 */
@SpringBootTest
@AutoConfigureMockMvc
@TestPropertySource(properties = {
        "app.auth.csrf-exempt-guest-bootstrap=false",
        "app.auth.rate-limit.requests=3",
        "app.auth.rate-limit.window=1m"})
class AuthEndpointHardeningTest {

    @Autowired
    MockMvc mockMvc;

    private static String login(String email) {
        return "{\"email\":\"%s\",\"password\":\"whatever-Password1\"}".formatted(email);
    }

    @Test
    void aBodylessCrossSiteGuestPostIsRefusedWithoutTheDoubleSubmitToken() throws Exception {
        // The forced-logout / cart-detach vector: no body means a plain cross-site <form method=post> reaches it,
        // and its Set-Cookie overwrites the victim's access_token.
        mockMvc.perform(post("/api/auth/guest")).andExpect(status().isForbidden());
    }

    @Test
    void aBodylessCrossSiteLogoutIsRefusedWithoutTheDoubleSubmitToken() throws Exception {
        mockMvc.perform(post("/api/auth/logout")).andExpect(status().isForbidden());
    }

    @Test
    void theJsonCredentialEndpointsStayExemptSoSignInKeepsWorking() throws Exception {
        // A cross-site <form> cannot produce a JSON content type, and there is no CORS mapping — so these keep
        // their exemption. 401 (bad credentials), not 403 (CSRF): the request reached the handler.
        mockMvc.perform(post("/api/auth/login").contentType(MediaType.APPLICATION_JSON)
                        .content(login("nobody-" + UUID.randomUUID() + "@example.com")))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void tooManyAttemptsOnOneCredentialEndpointAreThrottled() throws Exception {
        String email = "stuffing-" + UUID.randomUUID() + "@example.com";
        for (int attempt = 1; attempt <= 3; attempt++) {
            mockMvc.perform(post("/api/auth/login").contentType(MediaType.APPLICATION_JSON).content(login(email))
                            .header("X-Forwarded-For", "203.0.113.7"))
                    .andExpect(status().isUnauthorized());
        }

        mockMvc.perform(post("/api/auth/login").contentType(MediaType.APPLICATION_JSON).content(login(email))
                        .header("X-Forwarded-For", "203.0.113.7"))
                .andExpect(status().isTooManyRequests())
                .andExpect(jsonPath("$.code").value("RATE_LIMITED"))
                .andExpect(result -> result.getResponse().getHeader("Retry-After"));
    }

    @Test
    void theLimitIsPerClientNotGlobal() throws Exception {
        for (int attempt = 1; attempt <= 4; attempt++) {
            mockMvc.perform(post("/api/auth/login").contentType(MediaType.APPLICATION_JSON)
                            .content(login("a@example.com")).header("X-Forwarded-For", "198.51.100.1"))
                    .andReturn();
        }

        // A different client is unaffected by the noisy one — otherwise one abuser locks out the storefront.
        mockMvc.perform(post("/api/auth/login").contentType(MediaType.APPLICATION_JSON)
                        .content(login("b@example.com")).header("X-Forwarded-For", "198.51.100.2"))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void guestBootstrapIsNotThrottled() throws Exception {
        // Excluded on purpose: every first visit hits it, and behind a proxy that does not set X-Forwarded-For all
        // visitors would share one bucket. 403 here is the CSRF check above, not the rate limit.
        for (int attempt = 1; attempt <= 6; attempt++) {
            mockMvc.perform(post("/api/auth/guest").header("X-Forwarded-For", "192.0.2.9"))
                    .andExpect(status().isForbidden());
        }
    }
}
