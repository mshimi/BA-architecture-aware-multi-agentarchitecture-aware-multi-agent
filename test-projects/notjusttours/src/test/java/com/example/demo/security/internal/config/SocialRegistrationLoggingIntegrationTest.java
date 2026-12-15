package com.example.demo.security.internal.config;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

import com.example.demo.iam.SignupSource;
import com.example.demo.iam.internal.application.OAuthIdentityClient;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.HexFormat;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

@SpringBootTest(properties = {
        "app.registration.logging.enabled=true",
        "app.registration.logging.hash-key=test-only-social-logging-hash-secret-123456",
        "app.public.rate-limit.enabled=true",
        "app.public.rate-limit.hash-key=test-only-social-public-hash-secret-123456",
        "app.public.rate-limit.proof-secret=test-only-social-proof-secret-123456",
        "app.auth.rate-limit.requests=2"
})
@AutoConfigureMockMvc
class SocialRegistrationLoggingIntegrationTest {

    private static final String HASH = "test-only-social-logging-hash-secret-123456";
    private static final String PROOF = "test-only-social-proof-secret-123456";
    @Autowired MockMvc mvc;
    @Autowired JdbcTemplate jdbc;
    @MockitoBean OAuthIdentityClient oauth;

    @BeforeEach
    @AfterEach
    void resetCapture() {
        jdbc.update("""
                update registration_capture
                set capture_id = null, started_at = 'epoch', expires_at = 'epoch', started_by = null
                where singleton
                """);
    }

    @ParameterizedTest
    @EnumSource(value = SignupSource.class, names = {"GOOGLE", "APPLE", "FACEBOOK"})
    void distinguishesNewAccountsFromReturningUsersAndRecordsThrottling(SignupSource source)
            throws Exception {
        String ip = "192.0.2." + (40 + source.ordinal());
        String email = "social-" + UUID.randomUUID() + "@example.com";
        String subject = "private-provider-subject-" + UUID.randomUUID();
        when(oauth.exchange(eq(source), anyString()))
                .thenReturn(new OAuthIdentityClient.OAuthIdentity(subject, email, "Ada Lovelace"));
        jdbc.update("""
                update registration_capture
                set capture_id = ?, started_at = statement_timestamp(),
                    expires_at = statement_timestamp() + interval '15 minutes'
                where singleton
                """, UUID.randomUUID());

        mvc.perform(request(source, ip).content("{\"authorizationCode\":\"private-first-code\"}"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.newlyRegistered").value(true))
                .andExpect(cookie().exists("access_token"));
        mvc.perform(request(source, ip).content("{\"authorizationCode\":\"private-second-code\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.newlyRegistered").value(false))
                .andExpect(cookie().exists("access_token"));
        mvc.perform(request(source, ip).content("{\"authorizationCode\":\"private-third-code\"}"))
                .andExpect(status().isTooManyRequests());
        verify(oauth, times(2)).exchange(eq(source), anyString());

        Map<String, Object> created = attempt(ip, 201);
        Map<String, Object> signedIn = attempt(ip, 200);
        Map<String, Object> limited = attempt(ip, 429);
        assertThat(created.get("outcome")).isEqualTo("CREATED");
        assertThat(created.get("verification_required")).isEqualTo(false);
        assertThat(signedIn.get("outcome")).isEqualTo("SIGNED_IN");
        assertThat(signedIn.get("verification_required")).isNull();
        assertThat(signedIn.get("user_id")).isEqualTo(created.get("user_id"));
        assertThat(signedIn.get("email_hash")).isEqualTo(created.get("email_hash"));
        assertThat(limited.get("outcome")).isEqualTo("RATE_LIMITED");
        assertThat(limited.get("user_id")).isNull();
        for (var row : java.util.List.of(created, signedIn, limited)) {
            assertThat(row.get("source")).isEqualTo(source.name());
            assertThat(row.get("honeypot_filled")).isNull();
            assertThat(row.toString()).doesNotContain(
                    email, subject, "private-first-code", "private-second-code", "private-third-code");
        }
        assertThat(jdbc.queryForObject("""
                select count(*) from registration_attempt_details d
                join registration_attempts a on a.id = d.attempt_id
                where a.ip_hash = ?
                """, Long.class, ipHash(ip))).isEqualTo(3L);
    }

    @ParameterizedTest
    @EnumSource(value = SignupSource.class, names = {"GOOGLE", "APPLE", "FACEBOOK"})
    void recordsProviderFailuresAndMalformedBodies(SignupSource source) throws Exception {
        String ip = "198.51.100." + (40 + source.ordinal());
        when(oauth.exchange(eq(source), anyString()))
                .thenThrow(new IllegalStateException("Provider unavailable"));
        mvc.perform(request(source, ip).content("{\"authorizationCode\":\"private-failed-code\"}"))
                .andExpect(status().isBadGateway())
                .andExpect(cookie().doesNotExist("access_token"));
        mvc.perform(request(source, ip).content("{\"authorizationCode\":\"private-malformed-code\","))
                .andExpect(status().isBadRequest());
        verify(oauth, times(1)).exchange(eq(source), anyString());

        var failed = attempt(ip, 502);
        var malformed = attempt(ip, 400);
        assertThat(failed.get("outcome")).isEqualTo("ERROR");
        assertThat(malformed.get("outcome")).isEqualTo("INVALID");
        for (var row : java.util.List.of(failed, malformed)) {
            assertThat(row.get("source")).isEqualTo(source.name());
            assertThat(row.get("email_hash")).isNull();
            assertThat(row.get("user_id")).isNull();
            assertThat(row.toString()).doesNotContain("private-failed-code", "private-malformed-code");
        }
    }

    private Map<String, Object> attempt(String ip, int status) throws Exception {
        return jdbc.queryForMap("""
                select * from registration_attempts where ip_hash = ? and http_status = ?
                """, ipHash(ip), status);
    }

    private MockHttpServletRequestBuilder request(SignupSource source, String ip) throws Exception {
        String path = "/api/auth/" + source.name().toLowerCase(Locale.ROOT);
        String time = Long.toString(Instant.now().getEpochSecond());
        return post(path).contentType(MediaType.APPLICATION_JSON)
                .header("User-Agent", "social-logging-test")
                .header(ClientAddressProof.IP, ip)
                .header(ClientAddressProof.TIME, time)
                .header(ClientAddressProof.SIGNATURE, hmac(PROOF,
                        String.join("\n", "njt-client-ip-v1", time, "POST", path, ip)));
    }

    private static String ipHash(String ip) throws Exception {
        return hmac(HASH, "registration:v1\nip\n" + ip);
    }

    private static String hmac(String secret, String value) throws Exception {
        Mac mac = Mac.getInstance("HmacSHA256");
        mac.init(new SecretKeySpec(secret.getBytes(StandardCharsets.UTF_8), "HmacSHA256"));
        return HexFormat.of().formatHex(mac.doFinal(value.getBytes(StandardCharsets.UTF_8)));
    }
}
