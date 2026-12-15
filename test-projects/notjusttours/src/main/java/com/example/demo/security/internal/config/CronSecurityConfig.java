package com.example.demo.security.internal.config;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.List;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.annotation.Order;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configurers.AbstractHttpConfigurer;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.access.intercept.AuthorizationFilter;
import org.springframework.web.filter.OncePerRequestFilter;

/**
 * Security for the cron-trigger surface ({@code /internal/cron/**}) Cloud Scheduler calls: one shared
 * secret in the {@code X-Cron-Key} header, compared in constant time against {@code app.cron.secret}
 * (env {@code CRON_SECRET}, from Secret Manager). Nothing configured means nothing gets in — a blank
 * secret authenticates no one, so every request falls to the 401 (the same fail-closed stance as the
 * GYG chain and the frontend key).
 *
 * <p>Stateless, no CSRF (server-to-server, no browser session), no JWT — a caller with an admin token
 * has the admin API; this surface belongs to the scheduler alone. The filter is built with {@code new}
 * rather than as a {@code @Component}, so it exists only inside this chain and needs no
 * {@code FilterRegistrationBean} suppression dance.
 *
 * <p>Order 4 — after actuator (0), the API chain (1), api-docs (2) and GYG (3); ahead of the deny-all
 * fallback (100), which is what answered for {@code /internal/**} before this chain existed.
 */
@Configuration
class CronSecurityConfig {

    static final String HEADER = "X-Cron-Key";
    static final String ROLE = "ROLE_CRON";

    @Bean
    @Order(4)
    SecurityFilterChain cronSecurityFilterChain(HttpSecurity http,
            @Value("${app.cron.secret:}") String secret) throws Exception {
        http.securityMatcher("/internal/cron/**")
                .csrf(AbstractHttpConfigurer::disable)
                .sessionManagement(session -> session.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
                .addFilterBefore(new CronKeyFilter(secret), AuthorizationFilter.class)
                .authorizeHttpRequests(auth -> auth.anyRequest().hasAuthority(ROLE))
                .exceptionHandling(ex -> ex
                        .authenticationEntryPoint(ApiAuthErrorHandlers.entryPoint())
                        .accessDeniedHandler(ApiAuthErrorHandlers.accessDeniedHandler()));
        return http.build();
    }

    /** Grants {@link #ROLE} when the header matches the secret; otherwise stays anonymous → 401 above. */
    private static final class CronKeyFilter extends OncePerRequestFilter {

        private final String secret;

        private CronKeyFilter(String secret) {
            this.secret = secret == null ? "" : secret;
        }

        @Override
        protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response,
                FilterChain chain) throws ServletException, IOException {
            String provided = request.getHeader(HEADER);
            if (!secret.isBlank() && provided != null && MessageDigest.isEqual(
                    provided.getBytes(StandardCharsets.UTF_8), secret.getBytes(StandardCharsets.UTF_8))) {
                SecurityContextHolder.getContext().setAuthentication(
                        UsernamePasswordAuthenticationToken.authenticated(
                                "cloud-scheduler", null, List.of(new SimpleGrantedAuthority(ROLE))));
            }
            chain.doFilter(request, response);
        }
    }
}
