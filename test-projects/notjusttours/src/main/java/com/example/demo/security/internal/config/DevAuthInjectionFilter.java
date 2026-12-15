package com.example.demo.security.internal.config;

import com.example.demo.iam.AuthenticatedUser;
import com.example.demo.iam.Role;
import com.example.demo.security.TokenService;
import com.example.demo.shared.inputs.Email;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.Cookie;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletRequestWrapper;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.time.Duration;
import java.util.Set;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import org.springframework.http.HttpHeaders;
import org.springframework.http.ResponseCookie;
import org.springframework.web.filter.OncePerRequestFilter;

/**
 * <strong>DEV-ONLY</strong> (registered only under the {@code dev} profile, and only when
 * {@code app.dev.inject-auth} names a role — see {@link DevAuthConfig}). Auto-authenticates every
 * {@code /api/**} request as a fixed admin or customer so protected endpoints — and the whole frontend — work
 * without logging in, to switch auth off for a short while during local testing.
 *
 * <p>For each request it mints a REAL, signed token via {@link TokenService} for the configured principal, then:
 * <ol>
 *   <li>wraps the request so its {@code access_token} cookie carries that token — the normal resource-server
 *       pipeline ({@code CookieBearerTokenResolver} → {@code BearerTokenAuthenticationFilter} → the JWT converter)
 *       authenticates it, so {@code @CurrentUser} and role checks behave exactly as a real login (this filter runs
 *       before Spring Security's chain); and</li>
 *   <li>sets the same cookie on the response, so the browser holds the token and the frontend (its {@code /api/me}
 *       session read and the {@code proxy.ts} middleware) never sees an unauthenticated session.</li>
 * </ol>
 *
 * <p>Token-blind paths ({@code /api/auth/**}, {@code /api/public/**}) are left completely untouched so sign-in,
 * guest bootstrap and gateway webhooks keep working normally. There is no such bean in any non-dev profile.
 */
final class DevAuthInjectionFilter extends OncePerRequestFilter {

    private static final String ACCESS_TOKEN = "access_token";
    private static final String[] TOKEN_BLIND_PREFIXES = {"/api/auth/", "/api/public/"};

    private final TokenService tokenService;
    private final AuthenticatedUser principal;
    /**
     * The admin permission codes the injected token carries — every code there is, for the admin principal
     * (it has no account to resolve grants from, and a dev admin that could not open the admin-management
     * screens would be useless); empty for the customer.
     */
    private final Set<String> permissionCodes;
    /** The same {@code app.auth.token-ttl} the real sign-in uses — it was a third hard-coded 1h before (A6). */
    private final Duration tokenTtl;

    DevAuthInjectionFilter(TokenService tokenService, AuthenticatedUser principal, Set<String> permissionCodes,
            Duration tokenTtl) {
        this.tokenService = tokenService;
        this.principal = principal;
        this.permissionCodes = permissionCodes == null ? Set.of() : Set.copyOf(permissionCodes);
        this.tokenTtl = tokenTtl;
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException {
        if (principal == null || isTokenBlind(request.getRequestURI()) || !isLoopback(request)) {
            chain.doFilter(request, response);
            return;
        }
        String token = tokenService.issue(principal, permissionCodes);
        response.addHeader(HttpHeaders.SET_COOKIE, cookie(token).toString());
        chain.doFilter(new InjectedTokenRequest(request, token), response);
    }

    /**
     * Injection only for requests from THIS machine. The filter is dev-profile-only already, but a dev
     * instance is sometimes exposed on a LAN or a tunnel for a phone test — and auto-admin for whoever
     * finds the port is exactly the kind of standing surprise a second guard is for.
     */
    private static boolean isLoopback(HttpServletRequest request) {
        try {
            return java.net.InetAddress.getByName(request.getRemoteAddr()).isLoopbackAddress();
        } catch (java.net.UnknownHostException unresolvable) {
            return false;
        }
    }

    private static boolean isTokenBlind(String uri) {
        for (String prefix : TOKEN_BLIND_PREFIXES) {
            if (uri.startsWith(prefix)) {
                return true;
            }
        }
        return false;
    }

    private ResponseCookie cookie(String token) {
        return ResponseCookie.from(ACCESS_TOKEN, token)
                .httpOnly(true)
                .secure(false)
                .sameSite("Lax")
                .path("/")
                .maxAge(tokenTtl)
                .build();
    }

    /** Presents the injected dev token as the {@code access_token} cookie, replacing any real one on the request. */
    private static final class InjectedTokenRequest extends HttpServletRequestWrapper {

        private final Cookie[] cookies;

        InjectedTokenRequest(HttpServletRequest request, String token) {
            super(request);
            List<Cookie> merged = new ArrayList<>();
            Cookie[] existing = request.getCookies();
            if (existing != null) {
                for (Cookie c : existing) {
                    if (!ACCESS_TOKEN.equals(c.getName())) {
                        merged.add(c);
                    }
                }
            }
            merged.add(new Cookie(ACCESS_TOKEN, token));
            this.cookies = merged.toArray(new Cookie[0]);
        }

        @Override
        public Cookie[] getCookies() {
            return cookies.clone();
        }
    }

    // --- principal factories (used by DevAuthConfig) ---

    /** An admin principal (ROLE_ADMIN); the permissions it carries are the filter's own — every code, in dev. */
    static AuthenticatedUser admin(UUID id, String email, String name) {
        return new AuthenticatedUser(id, new Email(email), name, Role.ADMIN, null, false);
    }

    /** A customer principal. Point {@code id} at a real user id to resolve owner-scoped data (orders / cart). */
    static AuthenticatedUser customer(UUID id, String email, String name) {
        return new AuthenticatedUser(id, new Email(email), name, Role.CUSTOMER, null, false);
    }
}
