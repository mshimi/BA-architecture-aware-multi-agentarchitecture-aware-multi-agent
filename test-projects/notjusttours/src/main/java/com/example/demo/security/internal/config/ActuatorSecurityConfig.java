package com.example.demo.security.internal.config;

// Boot 4 package moves: EndpointRequest and HealthEndpoint left org.springframework.boot.actuate.*
import org.springframework.boot.health.actuate.endpoint.HealthEndpoint;
import org.springframework.boot.security.autoconfigure.actuate.web.servlet.EndpointRequest;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.annotation.Order;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configurers.AbstractHttpConfigurer;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.web.SecurityFilterChain;

/**
 * Security for the management surface ({@code /actuator/**}). This chain exists because
 * {@link ApiSecurityConfig}'s chain matches only {@code /api/**} — and once <em>any</em> user-defined
 * {@code SecurityFilterChain} exists, Boot's default security backs off entirely, so without this chain
 * every exposed actuator endpoint would be anonymous ({@code env} alone would leak the Stripe key, JWT key
 * locations and the revalidate secret; exposure is additionally enumerated in {@code application.properties}).
 *
 * <p>Rules: the health endpoint (including the {@code /health/liveness} and {@code /health/readiness}
 * probe groups) is anonymous — the platform's probes carry no credentials; details/components still need
 * authorization ({@code show-details=when-authorized}). Everything else — {@code info}, {@code prometheus},
 * and especially {@code loggers} (a <strong>write</strong> endpoint: POST changes levels at runtime) —
 * requires {@code ROLE_ADMIN}, authenticated with the same JWT setup as the API chain (cookie or
 * {@code Authorization} header).
 *
 * <p>CSRF is off for this chain: the only state-changing endpoint ({@code loggers}) accepts
 * {@code application/json} exclusively, which a cross-site form cannot produce, there is no CORS
 * configuration to let a script try, and requiring the double-submit header would break header-authenticated
 * ops tooling (curl / dashboards) for no gain.
 */
@Configuration
class ActuatorSecurityConfig {

    @Bean
    @Order(0) // ahead of the /api/** chain — narrow matcher first
    SecurityFilterChain actuatorSecurityFilterChain(HttpSecurity http) throws Exception {
        // The PATH, not EndpointRequest.toAnyEndpoint(): that matcher covers only EXPOSED endpoints, so a
        // request for an unexposed one (/actuator/env) fell past this chain into the deny-all fallback and
        // answered 403 — "this exists and you may not have it" — where the honest answer is the MVC 404 an
        // admin gets here after authorization ("no such thing"). The literal is the default management base
        // path; this app never remaps it.
        http.securityMatcher("/actuator/**")
                .csrf(AbstractHttpConfigurer::disable)
                .sessionManagement(session -> session.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
                .authorizeHttpRequests(auth -> auth
                        .requestMatchers(EndpointRequest.to(HealthEndpoint.class)).permitAll()
                        .anyRequest().hasRole("ADMIN"))
                .oauth2ResourceServer(oauth2 -> oauth2
                        .bearerTokenResolver(new CookieBearerTokenResolver())
                        .jwt(jwt -> jwt.jwtAuthenticationConverter(ApiSecurityConfig.jwtAuthenticationConverter()))
                        .authenticationEntryPoint(ApiAuthErrorHandlers.entryPoint())
                        .accessDeniedHandler(ApiAuthErrorHandlers.accessDeniedHandler()))
                .exceptionHandling(ex -> ex
                        .authenticationEntryPoint(ApiAuthErrorHandlers.entryPoint())
                        .accessDeniedHandler(ApiAuthErrorHandlers.accessDeniedHandler()));
        return http.build();
    }

    /**
     * The springdoc surface ({@code /v3/api-docs} + Swagger UI) — also outside {@code /api/**}, so without
     * this chain it would be anonymous. The spec discloses the whole API surface (paths, parameters,
     * constraint messages); admins only, same JWT wiring.
     */
    @Bean
    @Order(2)
    SecurityFilterChain apiDocsSecurityFilterChain(HttpSecurity http) throws Exception {
        http.securityMatcher("/v3/api-docs/**", "/v3/api-docs", "/swagger-ui/**", "/swagger-ui.html")
                .csrf(AbstractHttpConfigurer::disable)
                .sessionManagement(session -> session.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
                .authorizeHttpRequests(auth -> auth.anyRequest().hasRole("ADMIN"))
                .oauth2ResourceServer(oauth2 -> oauth2
                        .bearerTokenResolver(new CookieBearerTokenResolver())
                        .jwt(jwt -> jwt.jwtAuthenticationConverter(ApiSecurityConfig.jwtAuthenticationConverter()))
                        .authenticationEntryPoint(ApiAuthErrorHandlers.entryPoint())
                        .accessDeniedHandler(ApiAuthErrorHandlers.accessDeniedHandler()))
                .exceptionHandling(ex -> ex
                        .authenticationEntryPoint(ApiAuthErrorHandlers.entryPoint())
                        .accessDeniedHandler(ApiAuthErrorHandlers.accessDeniedHandler()));
        return http.build();
    }
}
