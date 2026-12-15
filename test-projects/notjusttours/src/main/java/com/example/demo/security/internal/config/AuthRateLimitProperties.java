package com.example.demo.security.internal.config;

import java.time.Duration;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;

/**
 * Throttling for the credential endpoints ({@code app.auth.rate-limit.*}) — see {@link AuthRateLimitFilter}.
 * Nothing bounded authentication attempt volume before: unlimited password guesses per account, unlimited
 * verification and reset mails per address (token-web.md W10).
 *
 * @param enabled  whether the filter throttles at all. On by default; turn it off if an edge gateway or WAF owns
 *                 this instead — and record that decision, because nothing else in the app does.
 * @param requests how many attempts one client may make against one credential endpoint per {@code window}.
 * @param window   the fixed window the count applies to. Fixed rather than sliding, so a client can burst up to
 *                 twice {@code requests} across a window boundary — adequate for blunting credential stuffing and
 *                 mail-bombing, which is what this is for.
 */
@ConfigurationProperties("app.auth.rate-limit")
public record AuthRateLimitProperties(
        @DefaultValue("true") boolean enabled,
        @DefaultValue("10") int requests,
        @DefaultValue("1m") Duration window) {

    public AuthRateLimitProperties {
        if (requests < 1) {
            throw new IllegalArgumentException("app.auth.rate-limit.requests must be at least 1");
        }
        if (window == null || window.isZero() || window.isNegative()) {
            throw new IllegalArgumentException("app.auth.rate-limit.window must be a positive duration");
        }
    }
}
