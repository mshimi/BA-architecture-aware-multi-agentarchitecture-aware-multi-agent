package com.example.demo.security.internal.authorization.api;

import com.example.demo.security.internal.authorization.ApiSecurityRules;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configurers.AuthorizeHttpRequestsConfigurer;
import org.springframework.stereotype.Component;

/**
 * Frontend API surface ({@code /api/frontend/**}) — trusted server-to-server reads for the storefront SSR (content,
 * currencies, languages). Not open to the web: reachable only with the shared frontend key ({@code ROLE_FRONTEND},
 * granted by {@code FrontendKeyAuthenticationFilter}) or by an admin ({@code ROLE_ADMIN}).
 */
@Component
class FrontendApiRules implements ApiSecurityRules {

    @Override
    public void configure(AuthorizeHttpRequestsConfigurer<HttpSecurity>.AuthorizationManagerRequestMatcherRegistry authorize) {
        authorize.requestMatchers("/api/frontend/**").hasAnyRole("FRONTEND", "ADMIN");
    }

    @Override
    public int getOrder() {
        // Distinct from every other rule: three rules used to share 15, leaving their relative order to
        // the stability of a sort. Their paths are disjoint, so this is about determinism, not routing.
        return 12;
    }
}
