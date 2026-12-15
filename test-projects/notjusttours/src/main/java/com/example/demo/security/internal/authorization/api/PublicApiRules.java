package com.example.demo.security.internal.authorization.api;

import com.example.demo.security.internal.authorization.ApiSecurityRules;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configurers.AuthorizeHttpRequestsConfigurer;
import org.springframework.stereotype.Component;

/**
 * Public API surface — reachable without authentication. Includes the auth endpoints
 * ({@code /api/auth/**}, since sign-up / login issue the token) and any other openly readable API.
 */
@Component
class PublicApiRules implements ApiSecurityRules {

    @Override
    public void configure(AuthorizeHttpRequestsConfigurer<HttpSecurity>.AuthorizationManagerRequestMatcherRegistry authorize) {
        authorize.requestMatchers("/api/auth/**", "/api/public/**").permitAll();
    }

    @Override
    public int getOrder() {
        return 10;
    }
}