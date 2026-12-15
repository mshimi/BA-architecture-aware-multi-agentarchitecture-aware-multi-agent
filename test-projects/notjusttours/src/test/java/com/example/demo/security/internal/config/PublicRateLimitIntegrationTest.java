package com.example.demo.security.internal.config;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.HexFormat;
import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.RequestPostProcessor;

@SpringBootTest(properties = {
        "app.public.rate-limit.enabled=true",
        "app.public.rate-limit.hash-key=test-only-public-integration-hash-123456",
        "app.public.rate-limit.proof-secret=test-only-proxy-signing-secret-123456",
        "app.public.rate-limit.reads=2",
        "app.auth.rate-limit.requests=2",
        "app.frontend.revalidate-secret=test-frontend-key"
})
@AutoConfigureMockMvc
class PublicRateLimitIntegrationTest {

    @Autowired
    MockMvc mvc;

    @Test
    void publicRequestsAreCountedOnceAndCannotRotateTheirForwardedHeader() throws Exception {
        for (int i = 0; i < 2; i++) {
            mvc.perform(get("/api/public/rate-limit-test")
                            .with(proof("192.0.2.201"))
                            .header("X-Forwarded-For", "203.0.113." + i))
                    .andExpect(status().isNotFound());
        }
        mvc.perform(get("/api/public/rate-limit-test").with(proof("192.0.2.201")))
                .andExpect(status().isTooManyRequests())
                .andExpect(header().exists("Retry-After"))
                .andExpect(jsonPath("$.code").value("RATE_LIMITED"));
        mvc.perform(get("/api/public/rate-limit-test").with(proof("192.0.2.202")))
                .andExpect(status().isNotFound());
    }

    @Test
    void registrationUsesTheSharedStrictAllowance() throws Exception {
        for (int i = 0; i < 2; i++) {
            mvc.perform(post("/api/auth/register").with(proof("192.0.2.203"))
                            .contentType(MediaType.APPLICATION_JSON).content("{}"))
                    .andExpect(status().isBadRequest());
        }
        mvc.perform(post("/api/auth/register").with(proof("192.0.2.203"))
                        .contentType(MediaType.APPLICATION_JSON).content("{}"))
                .andExpect(status().isTooManyRequests());
    }

    @Test
    void unsignedRequestsCannotReachPublicHandlers() throws Exception {
        mvc.perform(get("/api/public/rate-limit-test")
                        .header("X-Forwarded-For", "192.0.2.204"))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("REQUEST_REJECTED"));
    }

    @Test
    void frontendKeyAllowsPublicReadsWithoutGrantingAdminAccess() throws Exception {
        mvc.perform(get("/api/public/rate-limit-test")
                        .header("X-Frontend-Key", "test-frontend-key"))
                .andExpect(status().isNotFound());
        mvc.perform(get("/api/admin/rate-limit-test")
                        .header("X-Frontend-Key", "test-frontend-key"))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void signedGuestCreationStillRequiresCsrfOrTheExistingFrontendCredential() throws Exception {
        mvc.perform(post("/api/auth/guest").with(proof("192.0.2.205")))
                .andExpect(status().isForbidden());
        mvc.perform(post("/api/auth/guest").with(proof("192.0.2.205"))
                        .header("X-Frontend-Key", "test-frontend-key"))
                .andExpect(status().isCreated());
    }

    private static RequestPostProcessor proof(String ip) {
        return request -> {
            try {
                String time = Long.toString(Instant.now().getEpochSecond());
                Mac mac = Mac.getInstance("HmacSHA256");
                mac.init(new SecretKeySpec(
                        "test-only-proxy-signing-secret-123456".getBytes(StandardCharsets.UTF_8),
                        "HmacSHA256"));
                String payload = String.join("\n", "njt-client-ip-v1", time,
                        request.getMethod(), request.getRequestURI(), ip);
                request.addHeader(ClientAddressProof.IP, ip);
                request.addHeader(ClientAddressProof.TIME, time);
                request.addHeader(ClientAddressProof.SIGNATURE,
                        HexFormat.of().formatHex(mac.doFinal(payload.getBytes(StandardCharsets.UTF_8))));
                return request;
            } catch (Exception failure) {
                throw new IllegalStateException(failure);
            }
        };
    }
}
