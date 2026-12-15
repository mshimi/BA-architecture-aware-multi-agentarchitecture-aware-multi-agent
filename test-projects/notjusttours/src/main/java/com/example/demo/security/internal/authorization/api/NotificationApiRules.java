package com.example.demo.security.internal.authorization.api;

import com.example.demo.security.internal.authorization.ApiSecurityRules;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configurers.AuthorizeHttpRequestsConfigurer;
import org.springframework.stereotype.Component;

/**
 * Notification push API ({@code /api/notifications/**}) — the customer's live Server-Sent-Events stream.
 * <strong>Customers only</strong>: a guest has no account to be notified about, and staff use their own tools.
 */
@Component
class NotificationApiRules implements ApiSecurityRules {

    @Override
    public void configure(AuthorizeHttpRequestsConfigurer<HttpSecurity>.AuthorizationManagerRequestMatcherRegistry authorize) {
        authorize.requestMatchers("/api/notifications/**").hasRole("CUSTOMER");
    }

    @Override
    public int getOrder() {
        return 18;
    }
}
