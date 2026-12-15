package com.example.demo.security.internal.authorization;

import org.springframework.core.Ordered;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configurers.AuthorizeHttpRequestsConfigurer;

/**
 * A contributor of authorization rules for the API ({@code /api/**}) filter chain. Each implementation
 * is a {@code @Component} that registers request matchers for the paths it owns; the API security config
 * injects them all (ordered), applies them, then adds the {@code anyRequest().authenticated()} fallback —
 * so the config never has to change when a new area of the API needs rules.
 *
 * <p><strong>Contract:</strong> only add specific {@code requestMatchers(...)} rules; never call
 * {@code anyRequest()} (the config owns the catch-all). More specific paths must use a lower
 * {@link #getOrder()} so they are evaluated before broader ones.
 */
public interface ApiSecurityRules extends Ordered {

    /** Register this contributor's matchers on the API chain's authorization registry. */
    void configure(AuthorizeHttpRequestsConfigurer<HttpSecurity>.AuthorizationManagerRequestMatcherRegistry authorize);

    @Override
    default int getOrder() {
        return 0;
    }
}