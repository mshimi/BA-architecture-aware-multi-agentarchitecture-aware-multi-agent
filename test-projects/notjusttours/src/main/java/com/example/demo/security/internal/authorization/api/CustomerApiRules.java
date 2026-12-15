package com.example.demo.security.internal.authorization.api;

import com.example.demo.security.internal.authorization.ApiSecurityRules;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configurers.AuthorizeHttpRequestsConfigurer;
import org.springframework.stereotype.Component;

/**
 * Customer API surface ({@code /api/customer/**}) — restricted to the {@code CUSTOMER} role.
 */
@Component
class CustomerApiRules implements ApiSecurityRules {

    @Override
    public void configure(AuthorizeHttpRequestsConfigurer<HttpSecurity>.AuthorizationManagerRequestMatcherRegistry authorize) {
        authorize.requestMatchers("/api/customer/**").hasRole("CUSTOMER");
    }

    @Override
    public int getOrder() {
        return 40;
    }
}