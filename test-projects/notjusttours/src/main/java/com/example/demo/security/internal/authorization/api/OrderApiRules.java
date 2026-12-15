package com.example.demo.security.internal.authorization.api;

import com.example.demo.security.internal.authorization.ApiSecurityRules;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configurers.AuthorizeHttpRequestsConfigurer;
import org.springframework.stereotype.Component;

/**
 * Order / checkout API surface ({@code /api/orders/**}) — <strong>customers only</strong>. A guest builds a cart
 * but must register before checkout; their cart follows them via the guest → customer merge. Ordered just after
 * the cart rules.
 */
@Component
class OrderApiRules implements ApiSecurityRules {

    @Override
    public void configure(AuthorizeHttpRequestsConfigurer<HttpSecurity>.AuthorizationManagerRequestMatcherRegistry authorize) {
        authorize.requestMatchers("/api/orders/**").hasRole("CUSTOMER");
    }

    @Override
    public int getOrder() {
        return 16;
    }
}
