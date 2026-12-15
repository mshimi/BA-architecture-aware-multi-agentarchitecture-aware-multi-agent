package com.example.demo.security.internal.config;

import com.github.benmanes.caffeine.cache.Cache;
import com.github.benmanes.caffeine.cache.Caffeine;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.util.Set;
import java.util.concurrent.atomic.AtomicInteger;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpMethod;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

/**
 * Legacy local limiter, used only while shared public rate limiting is disabled.
 *
 * Bounds attempt volume on the credential endpoints (token-web.md W10): a fixed number of attempts per client per
 * window, per endpoint. Nothing throttled authentication before — unlimited password guesses per account
 * (credential stuffing) and unlimited verification/reset mails per address (mail-bombing, and the sender
 * reputation that goes with it). The anti-enumeration 204s on {@code /forgot-password} and
 * {@code /resend-verification} are good, but they do not bound how often they can be asked.
 *
 * <p><strong>What is throttled and what is not.</strong> Only the endpoints that verify a credential or send mail
 * ({@link #LIMITED}). Deliberately excluded:
 * <ul>
 *   <li>{@code /api/auth/guest} — the highest-traffic path in the app (every first visit) and the one most likely
 *       to be throttled <em>wrongly</em>: behind a proxy that does not set {@code X-Forwarded-For}, every visitor
 *       shares one client key. W10's "unlimited guest minting" therefore stays open, recorded in the finding.</li>
 *   <li>{@code /api/auth/logout} — a bounded, harmless operation.</li>
 * </ul>
 *
 * <p><strong>Honest limits.</strong> The client key prefers the first {@code X-Forwarded-For} entry, since the
 * storefront reaches the API through a proxy and {@code getRemoteAddr()} would otherwise collapse every visitor
 * into one bucket. That header is client-controlled unless a trusted proxy overwrites it, so a determined attacker
 * can rotate it and evade this. It is abuse throttling, not an authorization control: the non-evadable half is a
 * per-account failed-attempt counter in {@code iam}, which W10 also asks for and which is <strong>not</strong>
 * built. Set {@code server.forward-headers-strategy=FRAMEWORK} when a trusted proxy fronts the app.
 */
@Component
public class AuthRateLimitFilter extends OncePerRequestFilter {

    private static final Logger log = LoggerFactory.getLogger(AuthRateLimitFilter.class);

    /**
     * The endpoints that check a credential or send mail — everything an attacker would want to repeat.
     * {@code /api/public/contact} rides along: it is anonymous, opens a ticket and alerts the staff inbox,
     * so an unthrottled loop is a desk-flooding primitive.
     */
    static final Set<String> LIMITED = Set.of(
            "/api/auth/login",
            "/api/auth/register",
            "/api/auth/google",
            "/api/auth/apple",
            "/api/auth/facebook",
            "/api/auth/forgot-password",
            "/api/auth/reset-password",
            "/api/auth/resend-verification",
            "/api/auth/verify",
            "/api/auth/email-change/confirm",
            "/api/public/contact");

    private final AuthRateLimitProperties properties;
    private final PublicRateLimitProperties publicProperties;
    private final Cache<String, AtomicInteger> attempts;

    AuthRateLimitFilter(AuthRateLimitProperties properties, PublicRateLimitProperties publicProperties) {
        this.properties = properties;
        this.publicProperties = publicProperties;
        this.attempts = Caffeine.newBuilder()
                // entries live exactly one window, so the counter resets by expiry rather than by a scheduler
                .expireAfterWrite(properties.window())
                .maximumSize(100_000)
                .build();
    }

    @Override
    protected boolean shouldNotFilter(HttpServletRequest request) {
        return publicProperties.enabled() || !properties.enabled()
                || !HttpMethod.POST.matches(request.getMethod())
                || !LIMITED.contains(request.getRequestURI());
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException {
        String key = clientOf(request) + " " + request.getRequestURI();
        int used = attempts.get(key, ignored -> new AtomicInteger()).incrementAndGet();
        if (used > properties.requests()) {
            log.warn("rate-limited {} attempts on {} from {}", used, request.getRequestURI(), clientOf(request));
            ApiAuthErrorHandlers.tooManyRequests(response, properties.window().toSeconds());
            return;
        }
        chain.doFilter(request, response);
    }

    /**
     * The caller, as far as this can be known: the first {@code X-Forwarded-For} entry (the original client when a
     * proxy fronts the app), else the socket address. See the class Javadoc on why this is not trustworthy.
     */
    private static String clientOf(HttpServletRequest request) {
        String forwarded = request.getHeader("X-Forwarded-For");
        if (forwarded != null && !forwarded.isBlank()) {
            int comma = forwarded.indexOf(',');
            String first = (comma < 0 ? forwarded : forwarded.substring(0, comma)).trim();
            if (!first.isEmpty()) {
                return first;
            }
        }
        String remote = request.getRemoteAddr();
        return remote == null ? "unknown" : remote;
    }
}
