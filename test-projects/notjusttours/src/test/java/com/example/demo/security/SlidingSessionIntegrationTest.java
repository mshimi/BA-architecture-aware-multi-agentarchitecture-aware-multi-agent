package com.example.demo.security;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.cookie;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.example.demo.iam.AuthenticatedUser;
import com.example.demo.iam.Role;
import com.example.demo.shared.inputs.Email;
import jakarta.servlet.http.Cookie;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.security.oauth2.jwt.JwtClaimsSet;
import org.springframework.security.oauth2.jwt.JwtEncoder;
import org.springframework.security.oauth2.jwt.JwtEncoderParameters;
import org.springframework.test.web.servlet.MockMvc;

/**
 * The sliding session end to end (CC-5): a browser whose {@code access_token} cookie is more than half spent gets
 * a fresh one on the way out, so an active session is not cut off at {@code app.auth.token-ttl} — which used to
 * mean a hard stop 60 minutes in, possibly mid-checkout, with re-login as the only recovery.
 *
 * <p>The exclusions are the part worth pinning: renewing during {@code POST /api/auth/logout} would resurrect the
 * session the user just ended, and a header-bearing client manages its own tokens.
 */
@SpringBootTest
@AutoConfigureMockMvc
class SlidingSessionIntegrationTest {

    @Autowired
    MockMvc mockMvc;

    @Autowired
    TokenService tokenService;

    @Autowired
    JwtEncoder jwtEncoder;

    /** A correctly signed customer token with {@code remaining} left of its hour, and a young session. */
    private String mostlySpentToken() {
        Instant now = Instant.now();
        JwtClaimsSet claims = JwtClaimsSet.builder()
                .issuer("notjusttours")
                .issuedAt(now.minus(Duration.ofMinutes(50)))
                .expiresAt(now.plus(Duration.ofMinutes(10)))
                .claim("sst", now.minus(Duration.ofMinutes(50)).getEpochSecond())
                .subject(UUID.randomUUID().toString())
                .claim("email", "cara@example.com")
                .claim("name", "Cara")
                .claim("authorities", List.of("ROLE_CUSTOMER"))
                .build();
        return jwtEncoder.encode(JwtEncoderParameters.from(claims)).getTokenValue();
    }

    private String freshToken() {
        return tokenService.issue(new AuthenticatedUser(
                UUID.randomUUID(), new Email("cara@example.com"), "Cara", Role.CUSTOMER, null, false));
    }

    @Test
    void aMostlySpentCookieIsReissuedOnAnOrdinaryRequest() throws Exception {
        String spent = mostlySpentToken();

        Cookie renewed = mockMvc.perform(get("/api/me").cookie(new Cookie("access_token", spent)))
                .andExpect(status().isOk())
                .andExpect(cookie().exists("access_token"))
                .andReturn().getResponse().getCookie("access_token");

        assertThat(renewed).isNotNull();
        assertThat(renewed.getValue()).isNotEqualTo(spent);
        assertThat(renewed.isHttpOnly()).isTrue();
        assertThat(renewed.getMaxAge()).isPositive();
    }

    @Test
    void aFreshCookieIsLeftAlone() throws Exception {
        mockMvc.perform(get("/api/me").cookie(new Cookie("access_token", freshToken())))
                .andExpect(status().isOk())
                .andExpect(cookie().doesNotExist("access_token"));
    }

    @Test
    void logoutIsNeverRenewed() throws Exception {
        // Only the clearing cookie may come back — a renewal here would resurrect the session being ended.
        String csrf = UUID.randomUUID().toString();
        mockMvc.perform(post("/api/auth/logout")
                        .cookie(new Cookie("access_token", mostlySpentToken()), new Cookie("XSRF-TOKEN", csrf))
                        .header("X-XSRF-TOKEN", csrf))   // required since F5 narrowed the CSRF exemption
                .andExpect(status().isNoContent())
                .andExpect(cookie().maxAge("access_token", 0));
    }

    @Test
    void aHeaderBearingClientGetsNoCookie() throws Exception {
        mockMvc.perform(get("/api/me").header("Authorization", "Bearer " + mostlySpentToken()))
                .andExpect(status().isOk())
                .andExpect(cookie().doesNotExist("access_token"));
    }
}
