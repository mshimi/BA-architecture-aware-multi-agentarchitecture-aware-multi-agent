package com.example.demo.security.internal.web;

import java.time.Duration;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.ResponseCookie;
import org.springframework.stereotype.Component;

/**
 * Builds the {@code access_token} cookie that carries the JWT to the browser — always {@code HttpOnly}
 * (JavaScript can never read it) and {@code Path=/}. {@code Secure} and {@code SameSite} are
 * environment-configurable ({@code app.auth.cookie.*}): {@code Secure} defaults on for production but is
 * turned off in the {@code dev} profile (local {@code http://localhost}); {@code SameSite=Lax} suits an
 * SPA served from the same site.
 */
@Component
class AuthCookieFactory {

    static final String ACCESS_TOKEN = "access_token";

    private final boolean secure;
    private final String sameSite;

    AuthCookieFactory(@Value("${app.auth.cookie.secure:true}") boolean secure,
                      @Value("${app.auth.cookie.same-site:Lax}") String sameSite) {
        this.secure = secure;
        this.sameSite = sameSite;
    }

    /** A token cookie that lives for {@code maxAge} (match the JWT's TTL). */
    ResponseCookie token(String token, Duration maxAge) {
        return base(ACCESS_TOKEN, token).maxAge(maxAge).build();
    }

    /** A cookie that immediately clears the token (e.g. on logout). */
    ResponseCookie clearToken() {
        return base(ACCESS_TOKEN, "").maxAge(0).build();
    }

    private ResponseCookie.ResponseCookieBuilder base(String name, String value) {
        return ResponseCookie.from(name, value)
                .httpOnly(true)
                .secure(secure)
                .sameSite(sameSite)
                .path("/");
    }
}
