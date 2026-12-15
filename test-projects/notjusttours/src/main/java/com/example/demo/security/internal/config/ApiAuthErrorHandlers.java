package com.example.demo.security.internal.config;

import jakarta.servlet.http.Cookie;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseCookie;
import org.springframework.security.web.AuthenticationEntryPoint;
import org.springframework.security.web.access.AccessDeniedHandler;

/**
 * Explicit auth-failure responses for the {@code /api/**} chain. Instead of the resource-server's
 * default (a bare 401/403 with an empty body and a {@code WWW-Authenticate} header — and, when an
 * exception escapes the filter, a 500), these emit the app's standard error JSON.
 *
 * <ul>
 *   <li>{@link #entryPoint()} — authentication failed or is missing (no/expired/malformed token) → 401.</li>
 *   <li>{@link #accessDeniedHandler()} — authenticated but lacking the required role → 403.</li>
 *   <li>{@link #tooManyRequests(HttpServletResponse, long)} — the credential-endpoint rate limit → 429.</li>
 * </ul>
 *
 * <p>These run inside the filter chain, <em>before</em> the dispatcher, so {@code shared/web}'s advice never sees
 * them; the body is therefore written by hand here. It carries the same {@code code}/{@code message} pair the
 * advice emits, minus the RFC 9457 envelope — matching the four fields a client actually switches on. The values
 * are fixed constants (no caller-controlled text), so the JSON needs no escaping and this stays independent of any
 * {@code ObjectMapper} on the classpath.
 */
final class ApiAuthErrorHandlers {

    private ApiAuthErrorHandlers() {
    }

    /**
     * Rejects the request — and, when the token came from our own cookie, throws that cookie away.
     *
     * <p>Without the second part, one expired cookie is not a failed request but a stuck browser. The resource
     * server rejects a present-but-invalid token before any endpoint runs, <em>including</em> permit-all ones, so a
     * visitor whose hour-old token has lapsed gets a 401 for everything the cookie is sent with — and keeps getting
     * it, because nothing removes the cookie. Media was the visible symptom: every image on the site blank until
     * the browser was cleared by hand.
     *
     * <p>Clearing it makes that a single failed request. The next one is anonymous, which is all a public page ever
     * needed, and anything genuinely protected still answers 401 so the client can sign in again.
     */
    static AuthenticationEntryPoint entryPoint() {
        return (request, response, authException) -> {
            clearStaleAccessTokenCookie(request, response);
            write(response, HttpStatus.UNAUTHORIZED, "UNAUTHENTICATED",
                    "Authentication required or token invalid/expired");
        };
    }

    /**
     * Expire the {@code access_token} cookie, if the request carried one.
     *
     * <p>Only when it was actually sent: a caller using an {@code Authorization} header has no cookie of ours to
     * clear, and a request with no credentials at all was simply unauthenticated rather than stale.
     */
    private static void clearStaleAccessTokenCookie(HttpServletRequest request, HttpServletResponse response) {
        if (response.isCommitted() || request.getCookies() == null) {
            return;
        }
        boolean carriedCookie = false;
        for (Cookie cookie : request.getCookies()) {
            if (CookieBearerTokenResolver.ACCESS_TOKEN_COOKIE.equals(cookie.getName())
                    && cookie.getValue() != null && !cookie.getValue().isBlank()) {
                carriedCookie = true;
                break;
            }
        }
        if (!carriedCookie) {
            return;
        }
        // Attributes have to match the ones it was set with, or the browser keeps the original alongside this.
        response.addHeader(HttpHeaders.SET_COOKIE, ResponseCookie
                .from(CookieBearerTokenResolver.ACCESS_TOKEN_COOKIE, "")
                .httpOnly(true)
                .secure(request.isSecure())
                .path("/")
                .maxAge(0)
                .sameSite("Lax")
                .build()
                .toString());
    }

    static AccessDeniedHandler accessDeniedHandler() {
        return (request, response, accessDeniedException) ->
                write(response, HttpStatus.FORBIDDEN, "FORBIDDEN", "Insufficient privileges");
    }

    /** Too many attempts from one client against a credential endpoint; {@code retryAfter} is in seconds. */
    static void tooManyRequests(HttpServletResponse response, long retryAfter) throws IOException {
        response.setHeader(HttpHeaders.RETRY_AFTER, Long.toString(retryAfter));
        write(response, HttpStatus.TOO_MANY_REQUESTS, "RATE_LIMITED",
                "Too many attempts. Try again in a moment.");
    }

    private static void write(HttpServletResponse response, HttpStatus status, String code, String message)
            throws IOException {
        if (response.isCommitted()) {
            return;
        }
        response.setStatus(status.value());
        response.setContentType(MediaType.APPLICATION_JSON_VALUE);
        response.setCharacterEncoding(StandardCharsets.UTF_8.name());
        response.getWriter().write("{\"code\":\"" + code + "\",\"message\":\"" + message + "\"}");
    }
}
