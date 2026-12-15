package com.example.demo.getyourguide.internal.audit;

import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.annotation.Order;
import org.springframework.http.HttpMethod;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configurers.AbstractHttpConfigurer;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.oauth2.core.*;
import org.springframework.security.oauth2.jwt.*;
import org.springframework.security.web.SecurityFilterChain;

/** Separate Google identity boundary; application admin cookies/tokens cannot deliver audit events. */
@Configuration(proxyBeanMethods = false)
@ConditionalOnProperty(name = "app.getyourguide.audit.enabled", havingValue = "true")
class GygAuditPushSecurity {
    static final String PATH = "/internal/getyourguide/audit-push";

    @Bean @Order(5)
    SecurityFilterChain gygAuditPushChain(HttpSecurity http, GygAuditConfiguration.Settings settings) throws Exception {
        // Keep this decoder local to this chain, so it cannot replace the application's JWT decoder.
        var decoder = NimbusJwtDecoder.withJwkSetUri("https://www.googleapis.com/oauth2/v3/certs").build();
        decoder.setJwtValidator(validator(settings));
        return http.securityMatcher(PATH)
                .csrf(AbstractHttpConfigurer::disable)
                .sessionManagement(s -> s.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
                .authorizeHttpRequests(a -> a.requestMatchers(HttpMethod.POST, PATH).authenticated().anyRequest().denyAll())
                .oauth2ResourceServer(o -> o.jwt(j -> j.decoder(decoder)))
                .build();
    }

    static OAuth2TokenValidator<Jwt> validator(GygAuditConfiguration.Settings settings) {
        return new DelegatingOAuth2TokenValidator<>(JwtValidators.createDefaultWithIssuer("https://accounts.google.com"), jwt -> {
            boolean valid = jwt.getExpiresAt() != null && jwt.getAudience().contains(settings.pushAudience())
                    && settings.pushServiceAccount().equals(jwt.getClaimAsString("email"))
                    && Boolean.TRUE.equals(jwt.getClaimAsBoolean("email_verified"));
            return valid ? OAuth2TokenValidatorResult.success() : OAuth2TokenValidatorResult.failure(
                    new OAuth2Error("invalid_token", "Invalid audit push identity or audience", null));
        });
    }
}
