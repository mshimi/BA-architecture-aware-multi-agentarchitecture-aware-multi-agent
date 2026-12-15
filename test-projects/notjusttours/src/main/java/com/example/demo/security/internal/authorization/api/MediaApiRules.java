package com.example.demo.security.internal.authorization.api;

import com.example.demo.security.internal.authorization.ApiSecurityRules;
import org.springframework.http.HttpMethod;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configurers.AuthorizeHttpRequestsConfigurer;
import org.springframework.stereotype.Component;

/**
 * Media delivery ({@code GET /api/media/**}) — openly reachable. The endpoint itself gates private media
 * to its owner (a present Bearer token is still authenticated on a permit-all path), so the filter chain
 * only needs to let the read through; everything else under {@code /api/media} stays authenticated by the
 * catch-all.
 */
@Component
class MediaApiRules implements ApiSecurityRules {

    @Override
    public void configure(AuthorizeHttpRequestsConfigurer<HttpSecurity>.AuthorizationManagerRequestMatcherRegistry authorize) {
        authorize.requestMatchers(HttpMethod.GET, "/api/media/**").permitAll();
    }

    @Override
    public int getOrder() {
        return 14; // distinct on purpose — three rules used to share 15 (see FrontendApiRules)
    }
}
