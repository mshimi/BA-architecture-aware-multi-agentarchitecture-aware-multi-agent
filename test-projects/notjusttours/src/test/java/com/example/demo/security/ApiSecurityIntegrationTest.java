package com.example.demo.security;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.cookie;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.example.demo.iam.AuthenticatedUser;
import com.example.demo.iam.Role;
import com.example.demo.shared.inputs.Email;
import jakarta.servlet.http.Cookie;
import java.time.Instant;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.security.oauth2.jwt.JwtClaimsSet;
import org.springframework.security.oauth2.jwt.JwtEncoder;
import org.springframework.security.oauth2.jwt.JwtEncoderParameters;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.RequestPostProcessor;

/**
 * Verifies the {@code /api/**} resource-server chain: requests need a valid Bearer JWT, a real token
 * from {@link TokenService} is accepted, and the auth endpoints stay public. (404 = authenticated but
 * no handler for the path; for a public endpoint that exists, reaching the handler at all — not a
 * 401/403 — is the proof it is public.)
 */
@SpringBootTest
@AutoConfigureMockMvc
class ApiSecurityIntegrationTest {

    @Autowired
    MockMvc mockMvc;

    @Autowired
    TokenService tokenService;

    @Autowired
    JwtEncoder jwtEncoder;

    /** A correctly signed token whose {@code exp} is already in the past. */
    private String expiredToken() {
        Instant past = Instant.now().minusSeconds(3600);
        JwtClaimsSet claims = JwtClaimsSet.builder()
                .issuer("notjusttours")
                .issuedAt(past.minusSeconds(3600))
                .expiresAt(past)
                .subject(UUID.randomUUID().toString())
                .claim("authorities", List.of("ROLE_ADMIN", "ROLE_SUPPLIER"))
                .build();
        return jwtEncoder.encode(JwtEncoderParameters.from(claims)).getTokenValue();
    }

    @Test
    void rejectsApiRequestsWithoutAToken() throws Exception {
        mockMvc.perform(get("/api/anything")).andExpect(status().isUnauthorized());
    }

    @Test
    void expiredTokenOnAdminApiReturns401NotServerError() throws Exception {
        mockMvc.perform(get("/api/admin/anything").header("Authorization", "Bearer " + expiredToken()))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("UNAUTHENTICATED"));
    }

    @Test
    void expiredTokenOnSupplierApiReturns401NotServerError() throws Exception {
        mockMvc.perform(get("/api/supplier/anything").header("Authorization", "Bearer " + expiredToken()))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("UNAUTHENTICATED"));
    }

    @Test
    void malformedTokenReturns401NotServerError() throws Exception {
        mockMvc.perform(get("/api/admin/anything").header("Authorization", "Bearer not-a-real-jwt"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("UNAUTHENTICATED"));
    }

    @Test
    void customerTokenOnAdminApiReturns403WithJsonBody() throws Exception {
        String token = tokenService.issue(new AuthenticatedUser(
                UUID.randomUUID(), new Email("user@example.com"), "User", Role.CUSTOMER, null, false));

        mockMvc.perform(get("/api/admin/anything").header("Authorization", "Bearer " + token))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("FORBIDDEN"));
    }

    /**
     * The one permission-gated slice today: managing administrators. A plain admin — ROLE_ADMIN, no
     * PERM_MANAGE_ADMINS — is turned away with a 403 there and nowhere else; the same admin holding the permission
     * gets through (to a 404 here: the security chain answered, and no admin exists to find). Every other
     * {@code /api/admin/**} door stays role-only.
     */
    @Test
    void managingAdminsNeedsThePermissionNotJustTheRole() throws Exception {
        AuthenticatedUser admin = new AuthenticatedUser(
                UUID.randomUUID(), new Email("boss@example.com"), "Boss", Role.ADMIN, null, false);
        String roleOnly = tokenService.issue(admin, java.util.Set.of());
        String withPermission = tokenService.issue(admin, java.util.Set.of("MANAGE_ADMINS"));

        mockMvc.perform(get("/api/admin/admins/" + UUID.randomUUID()).header("Authorization", "Bearer " + roleOnly))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("FORBIDDEN"));
        mockMvc.perform(get("/api/admin/admins/" + UUID.randomUUID()).header("Authorization", "Bearer " + withPermission))
                .andExpect(status().isNotFound());
        // the rest of the admin surface does not ask for the permission
        mockMvc.perform(get("/api/admin/customers").header("Authorization", "Bearer " + roleOnly))
                .andExpect(status().isOk());
    }

    @Test
    void consecutiveBrowserWritesReceiveUsableCsrfCookies() throws Exception {
        String token = tokenService.issue(new AuthenticatedUser(
                UUID.randomUUID(), new Email("csrf@example.com"),
                "CSRF Test", Role.CUSTOMER, null, false));
        Cookie access = new Cookie("access_token", token);
        var response = mockMvc.perform(get("/api/anything").cookie(access))
                .andExpect(status().isNotFound())
                .andReturn().getResponse();

        for (int attempt = 0; attempt < 3; attempt++) {
            Cookie csrf = java.util.Arrays.stream(response.getCookies())
                    .filter(cookie -> cookie.getName().equals("XSRF-TOKEN"))
                    .reduce((previous, latest) -> latest)
                    .orElseThrow();
            org.assertj.core.api.Assertions.assertThat(csrf.getValue()).isNotBlank();

            // A nonexistent endpoint exercises security without changing data.
            response = mockMvc.perform(post("/api/anything")
                            .cookie(access, csrf)
                            .header("X-XSRF-TOKEN", csrf.getValue()))
                    .andExpect(status().isNotFound())
                    .andReturn().getResponse();
        }

        mockMvc.perform(post("/api/anything").cookie(access))
                .andExpect(status().isForbidden());
    }

    @Test
    void acceptsApiRequestsWithAValidToken() throws Exception {
        String token = tokenService.issue(new AuthenticatedUser(
                UUID.randomUUID(), new Email("user@example.com"), "User", Role.CUSTOMER, null, false));

        mockMvc.perform(get("/api/anything").header("Authorization", "Bearer " + token))
                .andExpect(status().isNotFound()); // past authentication; no handler for the path
    }

    @Test
    void leavesApiAuthEndpointsPublic() throws Exception {
        // permitAll → the bodyless request passes security and reaches the AuthController, which rejects
        // the missing @RequestBody with a 400. That it is handled at all (not 401/403) proves it is public.
        mockMvc.perform(post("/api/auth/login")).andExpect(status().isBadRequest());
    }

    @Test
    void guestEndpointMintsAGuestSessionAsAnHttpOnlyCookie() throws Exception {
        mockMvc.perform(post("/api/auth/guest")
                        // T03: the mint is CSRF-protected now — a browser call carries the double-submit pair.
                        .cookie(new Cookie("XSRF-TOKEN", "t")).header("X-XSRF-TOKEN", "t"))
                .andExpect(status().isCreated())
                .andExpect(cookie().exists("access_token"))
                .andExpect(cookie().httpOnly("access_token", true))
                .andExpect(jsonPath("$.role").value("GUEST"))
                .andExpect(jsonPath("$.guestId").isNotEmpty());
    }

    @Test
    void guestEndpointRenewsAnExistingGuestSessionKeepingItsGuestId() throws Exception {
        UUID guestId = UUID.randomUUID();
        Cookie existing = new Cookie("access_token", tokenService.issueGuest(guestId));

        // Renewal, not replacement: same guestId back (so the cart survives), fresh cookie, 200 not 201.
        mockMvc.perform(post("/api/auth/guest").cookie(existing)
                        .cookie(new Cookie("XSRF-TOKEN", "t")).header("X-XSRF-TOKEN", "t"))
                .andExpect(status().isOk())
                .andExpect(cookie().exists("access_token"))
                .andExpect(jsonPath("$.guestId").value(guestId.toString()));
    }

    @Test
    void authEndpointsStayReachableWithAnExpiredTokenCookie() throws Exception {
        // A stale cookie must never lock the user out of sign-in: the resolver ignores tokens on
        // /api/auth/**, so the request reaches the controller (400: missing body) instead of 401.
        Cookie stale = new Cookie("access_token", expiredToken());
        mockMvc.perform(post("/api/auth/login").cookie(stale)).andExpect(status().isBadRequest());
    }

    @Test
    void publicEndpointsStayReachableWithAnInvalidTokenCookie() throws Exception {
        // The public storefront must never blank out because the browser carries a dead token (e.g.
        // signed by a rotated key): the resolver ignores tokens on /api/public/**, so the request
        // reaches the (permit-all) endpoint instead of dying 401 in the resource-server filter.
        Cookie stale = new Cookie("access_token", expiredToken());
        mockMvc.perform(get("/api/public/live-excursions").cookie(stale)).andExpect(status().isOk());
    }

    @Test
    void guestEndpointWithAnInvalidCookieMintsAFreshGuest() throws Exception {
        Cookie garbage = new Cookie("access_token", "not-a-jwt");
        mockMvc.perform(post("/api/auth/guest").cookie(garbage)
                        .cookie(new Cookie("XSRF-TOKEN", "t")).header("X-XSRF-TOKEN", "t"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.guestId").isNotEmpty());
    }

    @Test
    void meReturnsTheSessionForACustomerToken() throws Exception {
        String token = tokenService.issue(new AuthenticatedUser(
                UUID.randomUUID(), new Email("user@example.com"), "Jane User", Role.CUSTOMER, null, false));

        mockMvc.perform(get("/api/me").header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.role").value("CUSTOMER"))
                .andExpect(jsonPath("$.user.email").value("user@example.com"))
                .andExpect(jsonPath("$.user.displayName").value("Jane User"));
    }

    @Test
    void meReturnsTheGuestSessionForAGuestToken() throws Exception {
        UUID guestId = UUID.randomUUID();
        String token = tokenService.issueGuest(guestId);

        mockMvc.perform(get("/api/me").header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.role").value("GUEST"))
                .andExpect(jsonPath("$.guestId").value(guestId.toString()));
    }

    @Test
    void meRequiresAuthentication() throws Exception {
        mockMvc.perform(get("/api/me")).andExpect(status().isUnauthorized());
    }

    @Test
    void logoutClearsTheAuthCookie() throws Exception {
        mockMvc.perform(post("/api/auth/logout").with(csrf()))
                .andExpect(status().isNoContent())
                .andExpect(cookie().exists("access_token"))
                .andExpect(cookie().maxAge("access_token", 0));
    }

    @Test
    void forgotPasswordIsAlwaysNoContentForAnUnknownEmail() throws Exception {
        mockMvc.perform(post("/api/auth/forgot-password")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"nobody@example.com\"}"))
                .andExpect(status().isNoContent());
    }

    @Test
    void resendVerificationIsAlwaysNoContentForAnUnknownEmail() throws Exception {
        mockMvc.perform(post("/api/auth/resend-verification")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"nobody@example.com\"}"))
                .andExpect(status().isNoContent());
    }

    @Test
    void resetPasswordWithABogusTokenIsRejected() throws Exception {
        mockMvc.perform(post("/api/auth/reset-password")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"token\":\"bogus-token\",\"newPassword\":\"Password1\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("TOKEN_INVALID"));
    }

    /**
     * The CSRF double-submit pair: the readable {@code XSRF-TOKEN} cookie plus the {@code X-XSRF-TOKEN} header
     * echoing it, which is what the SPA does. {@code /api/auth/logout} requires it since config-authz F5 narrowed
     * the exemption — a bodyless endpoint would otherwise be invocable by a cross-site form.
     */
    private static RequestPostProcessor csrf() {
        String token = UUID.randomUUID().toString();
        return request -> {
            request.setCookies(new Cookie("XSRF-TOKEN", token));
            request.addHeader("X-XSRF-TOKEN", token);
            return request;
        };
    }
}
