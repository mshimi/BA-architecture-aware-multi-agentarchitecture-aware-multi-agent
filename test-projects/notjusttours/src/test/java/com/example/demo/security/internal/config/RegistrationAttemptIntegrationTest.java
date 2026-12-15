package com.example.demo.security.internal.config;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.HexFormat;
import java.util.UUID;
import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.RequestPostProcessor;

@SpringBootTest(properties = {
        "app.registration.logging.enabled=true",
        "app.registration.logging.hash-key=test-only-registration-hashing-secret-123456",
        "app.public.rate-limit.enabled=true",
        "app.public.rate-limit.hash-key=test-only-registration-public-hash-123456",
        "app.public.rate-limit.proof-secret=test-only-proxy-signing-secret-123456",
        "app.auth.rate-limit.requests=1"
})
@AutoConfigureMockMvc
class RegistrationAttemptIntegrationTest {

    private static final String KEY = "test-only-registration-hashing-secret-123456";
    private static final String PROOF = "test-only-proxy-signing-secret-123456";
    @Autowired MockMvc mvc;
    @Autowired JdbcTemplate jdbc;

    @Test
    void honeypotRemainsObservationalAndRateLimitedRetriesAreAlsoRecorded() throws Exception {
        String email = "observed-" + UUID.randomUUID() + "@example.com";
        String body = """
                {"firstName":"Ada","lastName":"Lovelace","email":"%s",
                 "password":"Password1","company":"honeypot-content-must-not-be-stored"}
                """.formatted(email);
        mvc.perform(post("/api/auth/register").with(proof("192.0.2.210"))
                        .contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isCreated())
                .andExpect(cookie().doesNotExist("access_token"))
                .andExpect(jsonPath("$.verificationRequired").value(true));

        var created = jdbc.queryForMap(
                "select * from registration_attempts where email_hash = ?", hash("email", email));
        assertThat(created.get("outcome")).isEqualTo("CREATED");
        assertThat(created.get("honeypot_filled")).isEqualTo(true);
        assertThat(created.get("verification_required")).isEqualTo(true);
        assertThat(created.get("user_id")).isNotNull();
        assertThat(created.toString()).doesNotContain(email, "Password1", "honeypot-content");

        mvc.perform(post("/api/auth/register").with(proof("192.0.2.210"))
                        .contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isTooManyRequests());
        var blocked = jdbc.queryForMap("""
                select * from registration_attempts where ip_hash = ? and http_status = 429
                """, hash("ip", "192.0.2.210"));
        assertThat(blocked.get("outcome")).isEqualTo("RATE_LIMITED");
        assertThat(blocked.get("email_hash")).isNull();
        assertThat(blocked.get("honeypot_filled")).isNull();
    }

    @Test
    void malformedBodiesAreRecordedWithoutBeingCopied() throws Exception {
        mvc.perform(post("/api/auth/register").with(proof("192.0.2.211"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"password\":\"private-marker\","))
                .andExpect(status().isBadRequest());
        var row = jdbc.queryForMap(
                "select * from registration_attempts where ip_hash = ?", hash("ip", "192.0.2.211"));
        assertThat(row.get("outcome")).isEqualTo("INVALID");
        assertThat(row.get("email_hash")).isNull();
        assertThat(row.toString()).doesNotContain("private-marker");
    }

    @Test
    void unsignedRequestsAreRecordedWithoutTrustingTheirIpClaim() throws Exception {
        mvc.perform(post("/api/auth/register")
                        .header("X-Forwarded-For", "192.0.2.212")
                        .contentType(MediaType.APPLICATION_JSON).content("{}"))
                .andExpect(status().isForbidden());
        assertThat(jdbc.queryForObject("""
                select count(*) from registration_attempts
                where http_status = 403 and ip_hash is null
                """, Long.class)).isGreaterThanOrEqualTo(1L);
    }

    private static String hash(String purpose, String value) throws Exception {
        return hmac(KEY, "registration:v1\n" + purpose + "\n" + value);
    }

    private static String hmac(String secret, String value) throws Exception {
        Mac mac = Mac.getInstance("HmacSHA256");
        mac.init(new SecretKeySpec(secret.getBytes(StandardCharsets.UTF_8), "HmacSHA256"));
        return HexFormat.of().formatHex(mac.doFinal(value.getBytes(StandardCharsets.UTF_8)));
    }

    private static RequestPostProcessor proof(String ip) {
        return request -> {
            try {
                String time = Long.toString(Instant.now().getEpochSecond());
                request.addHeader(ClientAddressProof.IP, ip);
                request.addHeader(ClientAddressProof.TIME, time);
                request.addHeader(ClientAddressProof.SIGNATURE, hmac(PROOF,
                        String.join("\n", "njt-client-ip-v1", time,
                                request.getMethod(), request.getRequestURI(), ip)));
                return request;
            } catch (Exception failure) {
                throw new IllegalStateException(failure);
            }
        };
    }
}
