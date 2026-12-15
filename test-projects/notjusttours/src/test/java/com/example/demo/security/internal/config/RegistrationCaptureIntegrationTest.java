package com.example.demo.security.internal.config;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

import com.example.demo.iam.AuthenticatedUser;
import com.example.demo.iam.Role;
import com.example.demo.security.TokenService;
import com.example.demo.shared.inputs.Email;
import com.jayway.jsonpath.JsonPath;
import jakarta.servlet.http.Cookie;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.HexFormat;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.Executors;
import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

@SpringBootTest(properties = {
        "app.registration.logging.enabled=true",
        "app.registration.logging.hash-key=test-only-registration-hashing-secret-123456",
        "app.public.rate-limit.proof-secret=test-only-capture-proof-secret-123456"
})
@AutoConfigureMockMvc
class RegistrationCaptureIntegrationTest {

    private static final String BASE = "/api/admin/registration-security";
    private static final String VIEW = "VIEW_REGISTRATION_SECURITY";
    private static final String MANAGE = "MANAGE_REGISTRATION_SECURITY";
    private static final String PROOF = "test-only-capture-proof-secret-123456";
    @Autowired MockMvc mvc;
    @Autowired JdbcTemplate jdbc;
    @Autowired TokenService tokens;
    @Autowired RegistrationEvidenceCleanupJob cleanup;

    @BeforeEach
    @AfterEach
    void resetWindow() {
        jdbc.update("""
                update registration_capture
                set capture_id = null, started_at = 'epoch', expires_at = 'epoch', started_by = null
                where singleton
                """);
    }

    @Test
    void controlsRequireManagePermissionAndCsrf() throws Exception {
        mvc.perform(get(BASE + "/capture")).andExpect(status().isUnauthorized());
        mvc.perform(get(BASE + "/capture").header("Authorization", token(Role.CUSTOMER, Set.of(VIEW))))
                .andExpect(status().isForbidden());
        mvc.perform(get(BASE + "/capture").header("Authorization", token(Role.ADMIN, Set.of(VIEW))))
                .andExpect(status().isOk())
                .andExpect(header().string("Cache-Control", "no-store"));
        mvc.perform(write("/capture/start", token(Role.ADMIN, Set.of(VIEW))))
                .andExpect(status().isForbidden());
        mvc.perform(post(BASE + "/capture/start")
                        .header("Authorization", token(Role.ADMIN, Set.of(MANAGE))))
                .andExpect(status().isForbidden());
        mvc.perform(write("/capture/stop", token(Role.ADMIN, Set.of(MANAGE))).content("{}"))
                .andExpect(status().isBadRequest());
    }

    @Test
    void concurrentAndRepeatedStartsKeepOneWindowAndOneAuditEvent() throws Exception {
        String auth = token(Role.ADMIN, Set.of(VIEW, MANAGE));
        Callable<String> start = () -> mvc.perform(write("/capture/start", auth))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        try (var executor = Executors.newFixedThreadPool(2)) {
            var first = executor.submit(start);
            var second = executor.submit(start);
            String a = first.get();
            String b = second.get();
            String captureId = JsonPath.read(a, "$.captureId");
            assertThat((String) JsonPath.read(b, "$.captureId")).isEqualTo(captureId);
            assertThat((String) JsonPath.read(b, "$.expiresAt"))
                    .isEqualTo((String) JsonPath.read(a, "$.expiresAt"));
            Instant began = Instant.parse(JsonPath.read(a, "$.startedAt"));
            Instant expires = Instant.parse(JsonPath.read(a, "$.expiresAt"));
            assertThat(expires).isEqualTo(began.plusSeconds(900));
            assertThat(jdbc.queryForObject("""
                    select count(*) from registration_capture_events
                    where capture_id = ? and action = 'STARTED'
                    """, Long.class, UUID.fromString(captureId))).isEqualTo(1L);
            String again = start.call();
            assertThat((String) JsonPath.read(again, "$.expiresAt")).isEqualTo(expires.toString());

            mvc.perform(write("/capture/stop", auth)
                            .content("{\"captureId\":\"" + UUID.randomUUID() + "\"}"))
                    .andExpect(status().isOk()).andExpect(jsonPath("$.active").value(true));
            mvc.perform(write("/capture/stop", auth)
                            .content("{\"captureId\":\"" + captureId + "\"}"))
                    .andExpect(status().isOk()).andExpect(jsonPath("$.active").value(false));
            mvc.perform(write("/capture/stop", auth)
                            .content("{\"captureId\":\"" + captureId + "\"}"))
                    .andExpect(status().isOk()).andExpect(jsonPath("$.active").value(false));
            assertThat(jdbc.queryForObject("""
                    select count(*) from registration_capture_events
                    where capture_id = ? and action = 'STOPPED'
                    """, Long.class, UUID.fromString(captureId))).isEqualTo(1L);
        }
    }

    @Test
    void detailsAreCapturedOnlyInsideTheWindowAndOnlyTrustSignedIps() throws Exception {
        String auth = token(Role.ADMIN, Set.of(VIEW, MANAGE));
        String marker = "capture-test-" + UUID.randomUUID();
        register(marker + "-before", false);
        assertThat(detailCount(marker + "-before")).isZero();
        mvc.perform(write("/capture/start", auth)).andExpect(status().isOk());

        register(marker, true);
        var row = jdbc.queryForMap(
                "select * from registration_attempt_details where user_agent = ?", marker);
        assertThat(row.get("client_ip")).isEqualTo("192.0.2.230");
        assertThat(row.toString()).doesNotContain("private-body-marker");
        mvc.perform(get(BASE + "/attempts/" + row.get("attempt_id") + "/details")
                        .header("Authorization", auth))
                .andExpect(status().isOk())
                .andExpect(header().string("Cache-Control", "no-store"))
                .andExpect(jsonPath("$.details.clientIp").value("192.0.2.230"));

        register(marker + "-unsigned", false);
        assertThat(jdbc.queryForMap(
                "select * from registration_attempt_details where user_agent = ?", marker + "-unsigned")
                .get("client_ip")).isNull();

        jdbc.update("""
                update registration_capture
                set started_at = statement_timestamp() - interval '16 minutes',
                    expires_at = statement_timestamp() - interval '1 minute'
                where singleton
                """);
        register(marker + "-expired", true);
        assertThat(detailCount(marker + "-expired")).isZero();
        mvc.perform(get(BASE + "/capture").header("Authorization", auth))
                .andExpect(status().isOk()).andExpect(jsonPath("$.active").value(false));
    }

    @Test
    void retentionHidesExpiredDetailsAndPurgesOnlyExpiredEvidence() throws Exception {
        UUID recent = seedAttempt(1);
        UUID expired = seedAttempt(91);
        jdbc.update("""
                insert into registration_attempt_details
                    (attempt_id, capture_id, captured_at, client_ip, user_agent, accept_language)
                values (?, ?, statement_timestamp() - interval '8 days', null, 'old', '')
                """, recent, UUID.randomUUID());
        String auth = token(Role.ADMIN, Set.of(VIEW));
        mvc.perform(get(BASE + "/attempts/" + recent + "/details").header("Authorization", auth))
                .andExpect(status().isOk()).andExpect(jsonPath("$.details").isEmpty());
        cleanup.run();
        assertThat(jdbc.queryForObject(
                "select count(*) from registration_attempt_details where attempt_id = ?",
                Long.class, recent)).isZero();
        assertThat(jdbc.queryForObject("select count(*) from registration_attempts where id = ?",
                Long.class, recent)).isEqualTo(1L);
        assertThat(jdbc.queryForObject("select count(*) from registration_attempts where id = ?",
                Long.class, expired)).isZero();
    }

    private long detailCount(String agent) {
        return jdbc.queryForObject(
                "select count(*) from registration_attempt_details where user_agent = ?", Long.class, agent);
    }

    private UUID seedAttempt(int daysAgo) {
        UUID id = UUID.randomUUID();
        jdbc.update("""
                insert into registration_attempts (id, occurred_at, duration_ms, http_status, outcome)
                values (?, statement_timestamp() - (? * interval '1 day'), 1, 400, 'INVALID')
                """, id, daysAgo);
        return id;
    }

    private void register(String agent, boolean signed) throws Exception {
        var request = post("/api/auth/register")
                .header("User-Agent", agent)
                .header("Accept-Language", "en")
                .header("X-Forwarded-For", "192.0.2.231")
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"password\":\"private-body-marker\",");
        if (signed) {
            String timestamp = Long.toString(Instant.now().getEpochSecond());
            Mac mac = Mac.getInstance("HmacSHA256");
            mac.init(new SecretKeySpec(PROOF.getBytes(StandardCharsets.UTF_8), "HmacSHA256"));
            String signature = HexFormat.of().formatHex(mac.doFinal(String.join("\n",
                    "njt-client-ip-v1", timestamp, "POST", "/api/auth/register", "192.0.2.230")
                    .getBytes(StandardCharsets.UTF_8)));
            request.header(ClientAddressProof.IP, "192.0.2.230")
                    .header(ClientAddressProof.TIME, timestamp)
                    .header(ClientAddressProof.SIGNATURE, signature);
        }
        mvc.perform(request).andExpect(status().isBadRequest());
    }

    private MockHttpServletRequestBuilder write(String path, String auth) {
        return post(BASE + path).header("Authorization", auth)
                .cookie(new Cookie("XSRF-TOKEN", "capture-test"))
                .header("X-XSRF-TOKEN", "capture-test")
                .contentType(MediaType.APPLICATION_JSON);
    }

    private String token(Role role, Set<String> permissions) {
        return "Bearer " + tokens.issue(new AuthenticatedUser(UUID.randomUUID(),
                new Email("capture-admin@example.com"), "Capture admin", role, null, false), permissions);
    }
}
