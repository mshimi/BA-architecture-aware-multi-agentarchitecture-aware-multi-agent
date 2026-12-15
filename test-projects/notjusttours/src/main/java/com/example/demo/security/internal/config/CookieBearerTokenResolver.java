package com.example.demo.security.internal.config;

import jakarta.servlet.http.Cookie;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.security.oauth2.server.resource.web.BearerTokenResolver;
import org.springframework.security.oauth2.server.resource.web.DefaultBearerTokenResolver;

/**
 * Resolves the bearer JWT from the {@code access_token} cookie — the browser transport, since the token is
 * set as an {@code HttpOnly} cookie at sign-in (and the guest token likewise) so JavaScript can never read
 * it. Falls back to the standard {@code Authorization: Bearer} header for non-browser clients and tests.
 *
 * <p>Never resolves a token for {@code /api/auth/**} or {@code /api/public/**}: those endpoints are
 * public — auth issues credentials, and the public storefront reads no principal (locale / currency /
 * accommodation come from plain cookies) — so they must stay reachable no matter what the browser still
 * carries. Without this, a present-but-invalid cookie (expired user token, token signed by a rotated
 * key) would be rejected by the resource-server filter with a 401 <em>before</em> the permit-all
 * endpoint ever runs — locking users out of sign-in and blanking the public storefront (e.g. the
 * homepage rails) for anyone with a stale cookie. Endpoints that do need the incoming token (guest
 * renewal, cart merge at sign-in) read the cookie explicitly via {@code @CookieValue} and verify it
 * through {@code TokenService} instead.
 */
class CookieBearerTokenResolver implements BearerTokenResolver {

    static final String ACCESS_TOKEN_COOKIE = "access_token";

    /** Path prefixes that never authenticate — a token there is ignored, valid or not. */
    private static final String[] TOKEN_BLIND_PREFIXES = {"/api/auth/", "/api/public/"};

    private final BearerTokenResolver headerResolver = new DefaultBearerTokenResolver();

    @Override
    public String resolve(HttpServletRequest request) {
        for (String prefix : TOKEN_BLIND_PREFIXES) {
            if (request.getRequestURI().startsWith(prefix)) {
                return null;
            }
        }
        Cookie[] cookies = request.getCookies();
        if (cookies != null) {
            for (Cookie cookie : cookies) {
                if (ACCESS_TOKEN_COOKIE.equals(cookie.getName())
                        && cookie.getValue() != null && !cookie.getValue().isBlank()) {
                    return cookie.getValue();
                }
            }
        }
        return headerResolver.resolve(request);
    }
}
