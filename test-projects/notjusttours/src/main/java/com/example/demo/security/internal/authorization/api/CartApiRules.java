package com.example.demo.security.internal.authorization.api;

import com.example.demo.security.internal.authorization.ApiSecurityRules;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configurers.AuthorizeHttpRequestsConfigurer;
import org.springframework.stereotype.Component;

/**
 * Cart API surface ({@code /api/cart/**}) — reachable by both anonymous visitors ({@code GUEST}) and
 * signed-in {@code CUSTOMER}s, so a guest can build a cart that is later merged into their account.
 * Admins and suppliers have no cart. Ordered before the broader role areas.
 */
@Component
class CartApiRules implements ApiSecurityRules {

    @Override
    public void configure(AuthorizeHttpRequestsConfigurer<HttpSecurity>.AuthorizationManagerRequestMatcherRegistry authorize) {
        authorize.requestMatchers("/api/cart/**").hasAnyRole("GUEST", "CUSTOMER");
    }

    @Override
    public int getOrder() {
        return 15;
    }
}
