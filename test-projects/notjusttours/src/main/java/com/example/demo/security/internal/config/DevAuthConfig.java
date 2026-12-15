package com.example.demo.security.internal.config;

import com.example.demo.iam.AuthenticatedUser;
import com.example.demo.security.TokenService;
import com.example.demo.security.internal.authority.AdminPermissionResolver;
import java.util.Locale;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.web.servlet.FilterRegistrationBean;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Profile;
import org.springframework.core.Ordered;

/**
 * <strong>DEV-ONLY</strong> wiring for {@link DevAuthInjectionFilter} — present only under the {@code dev}
 * profile, so it can never exist in production. Reads {@code app.dev.inject-auth}:
 * <ul>
 *   <li>blank / absent → the filter is a no-op (auth behaves normally);</li>
 *   <li>{@code admin} → every {@code /api/**} request is authenticated as a full-power admin;</li>
 *   <li>{@code customer} → … as a customer (set {@code app.dev.customer-id} to a real user id so owner-scoped
 *       endpoints like orders / cart resolve real data).</li>
 * </ul>
 * The filter is registered ahead of Spring Security's chain so its injected {@code access_token} cookie is seen
 * by the resource-server resolver.
 */
@Configuration
@Profile("dev")
class DevAuthConfig {

    private static final Logger log = LoggerFactory.getLogger(DevAuthConfig.class);

    @Bean
    FilterRegistrationBean<DevAuthInjectionFilter> devAuthInjectionFilter(
            TokenService tokenService,
            AdminPermissionResolver permissions,
            AuthTokenProperties tokens,
            @Value("${app.dev.inject-auth:}") String mode,
            @Value("${app.dev.admin-id:00000000-0000-0000-0000-0000000000a1}") String adminId,
            @Value("${app.dev.admin-email:admin@notjusttours.com}") String adminEmail,
            @Value("${app.dev.admin-name:Dev Admin}") String adminName,
            @Value("${app.dev.customer-id:00000000-0000-0000-0000-0000000000c1}") String customerId,
            @Value("${app.dev.customer-email:customer@notjusttours.com}") String customerEmail,
            @Value("${app.dev.customer-name:Dev Customer}") String customerName) {

        AuthenticatedUser principal = switch (mode == null ? "" : mode.trim().toLowerCase(Locale.ROOT)) {
            case "admin" -> DevAuthInjectionFilter.admin(UUID.fromString(adminId), adminEmail, adminName);
            case "customer" -> DevAuthInjectionFilter.customer(UUID.fromString(customerId), customerEmail, customerName);
            default -> null;
        };

        if (principal != null) {
            log.warn("⚠  DEV AUTH INJECTION IS ON — every /api/** request is authenticated as {} <{}>. "
                    + "Blank out app.dev.inject-auth to disable. Never enable outside local dev.",
                    principal.role(), principal.email().value());
        }

        // The dev admin has no users row and therefore no grants to resolve — mint every code, so it can reach the
        // permission-gated admin-management endpoints too. (It is likewise absent from the admin list, never
        // "self", and not counted for the last-manager lockout — a token from thin air, by design.)
        java.util.Set<String> permissionCodes = principal != null && principal.role() == com.example.demo.iam.Role.ADMIN
                ? permissions.allPermissionCodes() : java.util.Set.of();
        FilterRegistrationBean<DevAuthInjectionFilter> registration = new FilterRegistrationBean<>(
                new DevAuthInjectionFilter(tokenService, principal, permissionCodes, tokens.tokenTtl()));
        registration.addUrlPatterns("/api/*");
        // Ahead of Spring Security's FilterChainProxy so the wrapped access_token cookie reaches the resolver.
        registration.setOrder(Ordered.HIGHEST_PRECEDENCE);
        return registration;
    }
}
