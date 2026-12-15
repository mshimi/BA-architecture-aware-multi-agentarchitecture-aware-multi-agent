package com.example.demo.security.internal.authorization.api;

import com.example.demo.security.internal.authorization.ApiSecurityRules;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configurers.AuthorizeHttpRequestsConfigurer;
import org.springframework.stereotype.Component;

/**
 * Supplier API surface ({@code /api/supplier/**}) — restricted to the {@code SUPPLIER} role.
 */
@Component
class SupplierApiRules implements ApiSecurityRules {

    @Override
    public void configure(AuthorizeHttpRequestsConfigurer<HttpSecurity>.AuthorizationManagerRequestMatcherRegistry authorize) {
        authorize.requestMatchers("/api/supplier/**").hasRole("SUPPLIER");
    }

    @Override
    public int getOrder() {
        return 30;
    }
}