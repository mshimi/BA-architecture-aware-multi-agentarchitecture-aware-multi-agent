package com.example.demo.security.internal.config;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.time.Duration;
import java.util.HexFormat;
import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DataAccessException;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import org.springframework.stereotype.Component;
import org.springframework.transaction.TransactionException;
import org.springframework.web.filter.OncePerRequestFilter;

/** Runs after authentication. Account, guest and service budgets use verified principal identities. */
@Component
class AccountRateLimitFilter extends OncePerRequestFilter {

    private static final Logger log = LoggerFactory.getLogger(AccountRateLimitFilter.class);
    private static final Duration WINDOW = Duration.ofMinutes(1);

    private final AccountRateLimitProperties properties;
    private final SharedRateLimiter limiter;
    private final SecretKeySpec hashKey;

    AccountRateLimitFilter(AccountRateLimitProperties properties, SharedRateLimiter limiter) {
        this.properties = properties;
        this.limiter = limiter;
        this.hashKey = properties.enabled()
                ? new SecretKeySpec(properties.hashKey().getBytes(StandardCharsets.UTF_8), "HmacSHA256")
                : null;
    }

    @Override
    protected boolean shouldNotFilter(HttpServletRequest request) {
        String path = path(request);
        return !properties.enabled()
                || "OPTIONS".equals(request.getMethod())
                || !path.startsWith("/api/")
                || path.startsWith("/api/auth/")
                || path.startsWith("/api/public/");
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response,
            FilterChain chain) throws ServletException, IOException {
        var authentication = SecurityContextHolder.getContext().getAuthentication();
        if (authentication == null || !authentication.isAuthenticated()) {
            chain.doFilter(request, response);
            return;
        }

        boolean jwtIdentity = authentication instanceof JwtAuthenticationToken;
        String group = jwtIdentity && hasRole(authentication, "ADMIN") ? "admin"
                : jwtIdentity && hasRole(authentication, "SUPPLIER") ? "supplier"
                : jwtIdentity && hasRole(authentication, "CUSTOMER") ? "customer"
                : jwtIdentity && hasRole(authentication, "GUEST") ? "guest"
                : hasRole(authentication, "FRONTEND") ? "frontend"
                : hasRole(authentication, "SERVICE") ? "service" : null;
        if (group == null) {
            chain.doFilter(request, response);
            return;
        }

        String subject = jwtIdentity
                ? ((JwtAuthenticationToken) authentication).getToken().getSubject()
                : authentication.getName();
        if (subject == null || subject.isBlank()) {
            ApiAuthErrorHandlers.entryPoint().commence(request, response,
                    new BadCredentialsException("Missing account identity"));
            return;
        }

        Policy policy = policy(request, group);
        String subjectHash = hash(subject, group);
        SharedRateLimiter.Decision decision;
        try {
            decision = limiter.acquire(policy.name(), subjectHash, policy.requests(), WINDOW);
        } catch (DataAccessException | TransactionException failure) {
            log.atError()
                    .addKeyValue("event", "account_rate_limit_unavailable")
                    .addKeyValue("policy", policy.name())
                    .addKeyValue("failure_type", failure.getClass().getSimpleName())
                    .log("Shared account rate limiter unavailable");
            response.setStatus(HttpServletResponse.SC_SERVICE_UNAVAILABLE);
            response.setHeader("Retry-After", "1");
            response.setHeader("Cache-Control", "no-store");
            response.setContentType("application/json");
            response.setCharacterEncoding(StandardCharsets.UTF_8.name());
            response.getWriter().write("""
                    {"code":"RATE_LIMIT_UNAVAILABLE","message":"Temporarily unavailable. Please retry shortly."}
                    """);
            return;
        }

        if (!decision.allowed()) {
            log.atWarn()
                    .addKeyValue("event", "account_rate_limited")
                    .addKeyValue("policy", policy.name())
                    .addKeyValue("subject_hash", subjectHash)
                    .addKeyValue("retry_after_seconds", decision.retryAfterSeconds())
                    .log("Account request allowance exceeded");
            response.setHeader("Cache-Control", "no-store");
            ApiAuthErrorHandlers.tooManyRequests(response, decision.retryAfterSeconds());
            return;
        }
        chain.doFilter(request, response);
    }

    private Policy policy(HttpServletRequest request, String group) {
        String path = path(request);
        boolean read = "GET".equals(request.getMethod()) || "HEAD".equals(request.getMethod());
        if ("GET".equals(request.getMethod())
                && (path.equals("/api/notifications/stream")
                || path.equals("/api/admin/notifications/stream"))) {
            return new Policy("account.stream", properties.streamConnections());
        }
        if (read && path.startsWith("/api/media/")) {
            return new Policy("account.media", properties.mediaReads());
        }
        if (!read && (path.equals("/api/account/change-password")
                || path.equals("/api/account/change-email")
                || path.equals("/api/account/credentials")
                || path.startsWith("/api/account/credentials/"))) {
            return new Policy("account.credentials", properties.credentialChanges());
        }
        if (group.equals("guest")) {
            return new Policy("guest" + (read ? ".read" : ".write"),
                    read ? properties.guestReads() : properties.guestWrites());
        }
        if (group.equals("frontend") || group.equals("service")) {
            return new Policy(group + (read ? ".read" : ".write"),
                    read ? properties.serviceReads() : properties.serviceWrites());
        }
        boolean customer = group.equals("customer");
        int limit = read
                ? (customer ? properties.customerReads() : properties.operatorReads())
                : (customer ? properties.customerWrites() : properties.operatorWrites());
        return new Policy(group + (read ? ".read" : ".write"), limit);
    }

    private String hash(String subject, String group) {
        String namespace = switch (group) {
            case "guest" -> "guest-rate-limit:v1";
            case "frontend", "service" -> "service-rate-limit:v1:" + group;
            default -> "account-rate-limit:v1";
        };
        try {
            Mac mac = Mac.getInstance("HmacSHA256");
            mac.init(hashKey);
            return HexFormat.of().formatHex(mac.doFinal(
                    (namespace + "\n" + subject).getBytes(StandardCharsets.UTF_8)));
        } catch (GeneralSecurityException failure) {
            throw new IllegalStateException("Cannot hash rate-limit identity", failure);
        }
    }

    private static boolean hasRole(Authentication authentication, String role) {
        return authentication.getAuthorities().stream()
                .anyMatch(authority -> authority.getAuthority().equals("ROLE_" + role));
    }

    private static String path(HttpServletRequest request) {
        return request.getRequestURI().substring(request.getContextPath().length());
    }

    private record Policy(String name, int requests) {}
}
