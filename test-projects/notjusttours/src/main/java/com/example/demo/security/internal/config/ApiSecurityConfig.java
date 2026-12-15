package com.example.demo.security.internal.config;

import com.example.demo.security.internal.authorization.ApiSecurityRules;
import com.example.demo.shared.web.IntegrationIpCooldown;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import com.example.demo.security.internal.web.SlidingSessionFilter;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationConverter;
import org.springframework.security.oauth2.server.resource.authentication.JwtGrantedAuthoritiesConverter;
import org.springframework.security.oauth2.server.resource.web.authentication.BearerTokenAuthenticationFilter;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.csrf.CookieCsrfTokenRepository;
import org.springframework.security.web.csrf.CsrfFilter;
import org.springframework.security.web.csrf.CsrfTokenRequestAttributeHandler;

/**
 * Security for the API surface ({@code /api/**}): every request must carry a valid Bearer JWT (validated
 * via the {@code JwtDecoder} bean from {@link JwtConfig}). Ordered first so its narrow matcher wins.
 *
 * <p>The token is carried by browsers as an {@code HttpOnly} {@code access_token} cookie (set at sign-in),
 * read by {@link CookieBearerTokenResolver} — which also accepts an {@code Authorization} header for
 * non-browser clients/tests. Because the cookie is sent ambiently, CSRF protection is enabled via the
 * stateless double-submit pattern ({@code CookieCsrfTokenRepository} + {@link CsrfCookieFilter}); the
 * credential-bearing auth endpoints ({@code /api/auth/**}) are exempt (they cannot be usefully forged).
 *
 * <p>No HTTP session is created ({@code STATELESS}). The per-path authorization rules are <strong>not</strong>
 * hard-coded here: every {@link ApiSecurityRules} bean is injected, applied in order, then the
 * {@code anyRequest().authenticated()} fallback is added — add a new {@code ApiSecurityRules} component to
 * introduce rules; this config never changes.
 *
 * <p>One extra authentication mechanism is wired in besides the JWT: {@link FrontendKeyAuthenticationFilter}
 * authenticates trusted frontend SSR reads on {@code /api/frontend/**} via a shared key header (see
 * {@code FrontendApiRules}).
 *
 * <p>{@link SlidingSessionFilter} sits just after authentication and re-issues the cookie for a token that is
 * more than half spent, so an active session is not cut off at {@link AuthTokenProperties#tokenTtl()}.
 */
@Configuration
@EnableConfigurationProperties({
        AuthTokenProperties.class, AuthRateLimitProperties.class, AccountRateLimitProperties.class,
        PublicRateLimitProperties.class, RegistrationLoggingProperties.class})
class ApiSecurityConfig {

    /**
     * The auth endpoints that stay CSRF-exempt (F5). Each carries a JSON body, which a cross-site
     * {@code <form>} cannot produce (it can only send {@code application/x-www-form-urlencoded},
     * {@code multipart/form-data} or {@code text/plain}), and there is no CORS configuration, so a scripted
     * cross-origin attempt dies on preflight. {@code /guest} and {@code /logout} are <strong>not</strong> here:
     * they take no body at all, so a plain cross-site form POST reaches them.
     *
     * <p>This exemption is a second line, not the first — if a permissive CORS mapping or a form-encoded variant is
     * ever added, these become forgeable and should require the token like everything else.
     */
    private static final String[] CSRF_EXEMPT_AUTH_ENDPOINTS = {
            "/api/auth/login", "/api/auth/register", "/api/auth/google", "/api/auth/apple", "/api/auth/facebook",
            "/api/auth/forgot-password", "/api/auth/reset-password", "/api/auth/resend-verification",
            "/api/auth/verify", "/api/auth/email-change/confirm"};

    @Bean
    @Order(1)
    SecurityFilterChain apiSecurityFilterChain(HttpSecurity http, List<ApiSecurityRules> rules,
            InternalServiceKeyFilter internalServiceKeyFilter, FrontendKeyAuthenticationFilter frontendKeyFilter, SlidingSessionFilter slidingSessionFilter,
            AuthRateLimitFilter authRateLimitFilter, AccountRateLimitFilter accountRateLimitFilter,
            PublicRateLimitFilter publicRateLimitFilter,
            RegistrationAttemptFilter registrationAttemptFilter,
            AuthTokenProperties tokens,
            @org.springframework.beans.factory.annotation.Value("${app.frontend.revalidate-secret:}")
            String frontendSecret,
            IntegrationIpCooldown integrationCooldown,
            @org.springframework.beans.factory.annotation.Value("${stripe.webhook-secret:}")
            String stripeWebhookSecret) throws Exception {
        var csrfHandler = new CsrfTokenRequestAttributeHandler();
        // Load replacement tokens immediately, including after authentication
        // clears the previous cookie, so consecutive browser writes keep working.
        csrfHandler.setCsrfRequestAttributeName(null);
        http.securityMatcher("/api/**")
                .csrf(csrf -> csrf
                        .csrfTokenRepository(CookieCsrfTokenRepository.withHttpOnlyFalse())
                        .csrfTokenRequestHandler(csrfHandler)
                        // Payment webhooks are server-to-server (verified by the gateway's signature, not CSRF)
                        // and carry no browser session. The auth exemption is narrowed to the JSON endpoints —
                        // see CSRF_EXEMPT_AUTH_ENDPOINTS and csrfExemptions(...).
                        .ignoringRequestMatchers(csrfExemptions(tokens, frontendSecret))
                        // Resource-server configuration adds its own broad bearer-token exemption at init.
                        // Our resolver also reads cookies, so enforce the intended matcher on the built filter.
                        .withObjectPostProcessor(new org.springframework.security.config.ObjectPostProcessor<CsrfFilter>() {
                            public <O extends CsrfFilter> O postProcess(O filter) {
                                var exemptions=csrfExemptions(tokens,frontendSecret);
                                filter.setRequireCsrfProtectionMatcher(request -> CsrfFilter.DEFAULT_CSRF_MATCHER.matches(request)
                                        && java.util.Arrays.stream(exemptions).noneMatch(matcher->matcher.matches(request)));
                                return filter;
                            }
                        }))
                .addFilterAfter(new CsrfCookieFilter(), CsrfFilter.class)
                // Before anything expensive: bound attempt volume on the credential endpoints (W10).
                .addFilterBefore(authRateLimitFilter, CsrfFilter.class)
                .addFilterBefore(publicRateLimitFilter, AuthRateLimitFilter.class)
                .addFilterBefore(integrationCooldown.filter(
                        IntegrationIpCooldown.Channel.STRIPE, !stripeWebhookSecret.isBlank()),
                        PublicRateLimitFilter.class)
                .addFilterBefore(registrationAttemptFilter, PublicRateLimitFilter.class)
                // Authenticates trusted frontend SSR reads on /api/frontend/** via the shared key header, before
                // the resource-server filter (which only runs when a bearer token is present, e.g. an admin).
                .addFilterBefore(frontendKeyFilter, BearerTokenAuthenticationFilter.class)
                .addFilterBefore(internalServiceKeyFilter, BearerTokenAuthenticationFilter.class)
                // Verified account identity owns the shared budget, independently of IP or session.
                .addFilterAfter(accountRateLimitFilter, BearerTokenAuthenticationFilter.class)
                // After authentication, so it can read the verified token: re-issues the access_token cookie
                // once a token is more than half spent, so an active session outlives one token's TTL (CC-5).
                .addFilterAfter(slidingSessionFilter, AccountRateLimitFilter.class)
                .sessionManagement(session -> session.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
                .authorizeHttpRequests(auth -> {
                    rules.stream().sorted(Comparator.comparingInt(Ordered::getOrder)).forEach(rule -> rule.configure(auth));
                    auth.anyRequest().authenticated();
                })
                .oauth2ResourceServer(oauth2 -> oauth2
                        .bearerTokenResolver(new CookieBearerTokenResolver())
                        .jwt(jwt -> jwt.jwtAuthenticationConverter(jwtAuthenticationConverter()))
                        // Used by BearerTokenAuthenticationFilter for a present-but-invalid token
                        // (expired/malformed/bad-signature) — turns it into our JSON 401, not a 500.
                        .authenticationEntryPoint(ApiAuthErrorHandlers.entryPoint())
                        .accessDeniedHandler(ApiAuthErrorHandlers.accessDeniedHandler()))
                // Used by ExceptionTranslationFilter for the no-token/anonymous path (401) and for an
                // authenticated-but-forbidden request (403).
                .exceptionHandling(ex -> ex
                        .authenticationEntryPoint(ApiAuthErrorHandlers.entryPoint())
                        .accessDeniedHandler(ApiAuthErrorHandlers.accessDeniedHandler()));
        return http.build();
    }

    /**
     * The hand-wired filters are {@code @Component}s (so the chain can inject them), which ALSO
     * makes Spring Boot register each as a plain servlet filter — running every one twice per request
     * (W: frontend-key "registered twice"; the same applied to rate limiting and session sliding). These
     * registrations exist only to switch the automatic servlet registration OFF; the security chain
     * placements above are the single place each filter runs.
     */
    @Bean
    org.springframework.boot.web.servlet.FilterRegistrationBean<FrontendKeyAuthenticationFilter>
            frontendKeyFilterServletRegistration(FrontendKeyAuthenticationFilter filter) {
        var registration = new org.springframework.boot.web.servlet.FilterRegistrationBean<>(filter);
        registration.setEnabled(false);
        return registration;
    }

    @Bean
    org.springframework.boot.web.servlet.FilterRegistrationBean<InternalServiceKeyFilter> internalServiceKeyRegistration(InternalServiceKeyFilter filter) {
        var registration=new org.springframework.boot.web.servlet.FilterRegistrationBean<>(filter);
        registration.setEnabled(false);return registration;
    }
    @Bean
    org.springframework.boot.web.servlet.FilterRegistrationBean<AuthRateLimitFilter>
            authRateLimitFilterServletRegistration(AuthRateLimitFilter filter) {
        var registration = new org.springframework.boot.web.servlet.FilterRegistrationBean<>(filter);
        registration.setEnabled(false);
        return registration;
    }

    @Bean
    org.springframework.boot.web.servlet.FilterRegistrationBean<RegistrationAttemptFilter>
            registrationAttemptFilterServletRegistration(RegistrationAttemptFilter filter) {
        var registration = new org.springframework.boot.web.servlet.FilterRegistrationBean<>(filter);
        registration.setEnabled(false);
        return registration;
    }

    @Bean
    org.springframework.boot.web.servlet.FilterRegistrationBean<PublicRateLimitFilter>
            publicRateLimitFilterServletRegistration(PublicRateLimitFilter filter) {
        var registration = new org.springframework.boot.web.servlet.FilterRegistrationBean<>(filter);
        registration.setEnabled(false);
        return registration;
    }

    @Bean
    org.springframework.boot.web.servlet.FilterRegistrationBean<AccountRateLimitFilter>
            accountRateLimitFilterServletRegistration(AccountRateLimitFilter filter) {
        var registration = new org.springframework.boot.web.servlet.FilterRegistrationBean<>(filter);
        registration.setEnabled(false);
        return registration;
    }

    @Bean
    org.springframework.boot.web.servlet.FilterRegistrationBean<SlidingSessionFilter>
            slidingSessionFilterServletRegistration(SlidingSessionFilter filter) {
        var registration = new org.springframework.boot.web.servlet.FilterRegistrationBean<>(filter);
        registration.setEnabled(false);
        return registration;
    }

    /**
     * Everything OUTSIDE {@code /api/**} and the actuator: deny. Without this, a request matching no
     * chain passed through with no security filters at all — harmless while nothing served there, and a
     * standing trap for the first thing that did. Ordered last so the real chains win their paths.
     */
    @Bean
    @Order(100)
    SecurityFilterChain fallbackDenyAllChain(HttpSecurity http) throws Exception {
        http.sessionManagement(session -> session.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
                .csrf(csrf -> csrf.disable())
                .authorizeHttpRequests(auth -> auth.anyRequest().denyAll());
        return http.build();
    }

    /**
     * The CSRF-exempt matchers. {@code /guest} (T03, closed 2026-09-06): the blanket exemption survives only
     * under the legacy escape hatch ({@code app.auth.csrf-exempt-guest-bootstrap=true}); by default the
     * exemption narrows to callers presenting the frontend key — the proxy's server-side first-visit mint,
     * which cannot echo a cookie it was never given, and which a cross-site form cannot fake (the key is a
     * server-only secret). Browser re-mints hold the {@code XSRF-TOKEN} cookie by then and pass ordinary
     * validation with the double-submit pair — no exemption involved. A blank key with the hatch off means
     * first-visit mints 403 until the key is configured: loud on purpose, the secret is already required for
     * the storefront's {@code /api/frontend} reads. {@code /logout} is protected unconditionally.
     */
    private static org.springframework.security.web.util.matcher.RequestMatcher[] csrfExemptions(
            AuthTokenProperties tokens, String frontendSecret) {
        List<org.springframework.security.web.util.matcher.RequestMatcher> exempt = new ArrayList<>();
        for (String path : CSRF_EXEMPT_AUTH_ENDPOINTS) {
            exempt.add(pathMatcher(path));
        }
        exempt.add(pathMatcher("/api/public/payments/**"));
        // Explicit server credentials are not ambient browser authentication. Cookie-only callers
        // still need CSRF, and the JWT authentication/role checks remain in force.
        var channelSources = pathMatcher("/api/admin/catalog/channel-sources/**");
        exempt.add(request -> channelSources.matches(request)
                && ((request.getHeader("Authorization") != null && request.getHeader("Authorization").startsWith("Bearer "))
                    || (request.getHeader(InternalServiceKeyFilter.HEADER)!=null && !request.getHeader(InternalServiceKeyFilter.HEADER).isBlank())));
        if (tokens.csrfExemptGuestBootstrap()) {
            exempt.add(pathMatcher("/api/auth/guest"));
        } else if (!frontendSecret.isBlank()) {
            byte[] secret = frontendSecret.getBytes(java.nio.charset.StandardCharsets.UTF_8);
            exempt.add(request -> "/api/auth/guest".equals(request.getRequestURI())
                    && matchesFrontendKey(request.getHeader(FrontendKeyAuthenticationFilter.HEADER), secret));
        }
        return exempt.toArray(org.springframework.security.web.util.matcher.RequestMatcher[]::new);
    }

    private static org.springframework.security.web.util.matcher.RequestMatcher pathMatcher(String pattern) {
        return org.springframework.security.web.servlet.util.matcher.PathPatternRequestMatcher
                .withDefaults().matcher(pattern);
    }

    /** Constant-time, like the frontend-key filter — a CSRF matcher must not become a timing oracle. */
    private static boolean matchesFrontendKey(String provided, byte[] secret) {
        return provided != null && java.security.MessageDigest.isEqual(
                provided.getBytes(java.nio.charset.StandardCharsets.UTF_8), secret);
    }

    /**
     * Reads our custom {@code authorities} claim verbatim — the values carry the
     * {@code ROLE_} prefix already, so no extra prefix is added. Package-private: the actuator chain
     * ({@link ActuatorSecurityConfig}) authenticates admins with the same converter.
     */
    static JwtAuthenticationConverter jwtAuthenticationConverter() {
        JwtGrantedAuthoritiesConverter authorities = new JwtGrantedAuthoritiesConverter();
        authorities.setAuthoritiesClaimName("authorities");
        authorities.setAuthorityPrefix("");

        JwtAuthenticationConverter converter = new JwtAuthenticationConverter();
        converter.setJwtGrantedAuthoritiesConverter(authorities);
        return converter;
    }
}
