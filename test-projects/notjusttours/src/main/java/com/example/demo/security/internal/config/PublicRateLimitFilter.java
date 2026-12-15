package com.example.demo.security.internal.config;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.MessageDigest;
import java.time.Duration;
import java.time.Instant;
import java.util.HexFormat;
import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.dao.DataAccessException;
import org.springframework.stereotype.Component;
import org.springframework.transaction.TransactionException;
import org.springframework.web.filter.OncePerRequestFilter;

/** Shared browser limits. Raw forwarding headers and unverified JWTs never identify the caller. */
@Component
class PublicRateLimitFilter extends OncePerRequestFilter {

    private static final Logger log = LoggerFactory.getLogger(PublicRateLimitFilter.class);
    private static final Duration WINDOW = Duration.ofMinutes(1);
    private static final String STRIPE_WEBHOOK = "/api/public/payments/stripe/webhook";

    private final PublicRateLimitProperties properties;
    private final AuthRateLimitProperties auth;
    private final SharedRateLimiter limiter;
    private final String frontendSecret;
    private final SecretKeySpec hashKey;

    PublicRateLimitFilter(PublicRateLimitProperties properties, AuthRateLimitProperties auth,
            SharedRateLimiter limiter,
            @Value("${app.frontend.revalidate-secret:}") String frontendSecret) {
        this.properties = properties;
        this.auth = auth;
        this.limiter = limiter;
        this.frontendSecret = frontendSecret;
        this.hashKey = properties.enabled()
                ? new SecretKeySpec(properties.hashKey().getBytes(StandardCharsets.UTF_8), "HmacSHA256")
                : null;
        if (properties.enabled() && auth.enabled()
                && (auth.requests() > 1_000_000 || auth.window().getNano() != 0
                || auth.window().getSeconds() < 1 || auth.window().getSeconds() > 86_400)) {
            throw new IllegalArgumentException(
                    "Shared authentication limits require whole-second windows between 1 and 86400 seconds");
        }
    }

    @Override
    protected boolean shouldNotFilter(HttpServletRequest request) {
        String path = path(request);
        return !properties.enabled()
                || "OPTIONS".equals(request.getMethod())
                || path.equals(STRIPE_WEBHOOK)
                || !(path.startsWith("/api/public/")
                    || path.startsWith("/api/auth/")
                    || (read(request) && path.startsWith("/api/media/")));
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response,
            FilterChain chain) throws ServletException, IOException {
        Policy policy = policy(request);
        String identity;
        var ip = ClientAddressProof.verify(request, properties.proofSecret(), Instant.now());
        if (ip.isPresent()) {
            identity = "ip\n" + ip.get();
        } else if (!hasProof(request) && trustedFrontendRead(request)) {
            // A stable service identity keeps shared cached reads independent of visitors and timestamps.
            identity = "service\nfrontend";
            policy = new Policy("public.frontend.read", properties.frontendReads(), WINDOW);
        } else {
            log.atWarn()
                    .addKeyValue("event", "public_request_identity_rejected")
                    .addKeyValue("policy", policy.name())
                    .log("Public request identity rejected");
            write(response, 403, "REQUEST_REJECTED", "Request could not be accepted.");
            return;
        }

        String subjectHash = hash(identity);
        SharedRateLimiter.Decision decision;
        try {
            decision = limiter.acquire(policy.name(), subjectHash, policy.requests(), policy.window());
        } catch (DataAccessException | TransactionException failure) {
            log.atError()
                    .addKeyValue("event", "public_rate_limit_unavailable")
                    .addKeyValue("policy", policy.name())
                    .addKeyValue("failure_type", failure.getClass().getSimpleName())
                    .log("Shared public rate limiter unavailable");
            response.setHeader("Retry-After", "1");
            write(response, 503, "RATE_LIMIT_UNAVAILABLE",
                    "Temporarily unavailable. Please retry shortly.");
            return;
        }

        if (!decision.allowed()) {
            log.atWarn()
                    .addKeyValue("event", "public_rate_limited")
                    .addKeyValue("policy", policy.name())
                    .addKeyValue("subject_hash", subjectHash)
                    .addKeyValue("retry_after_seconds", decision.retryAfterSeconds())
                    .log("Public request allowance exceeded");
            response.setHeader("Cache-Control", "no-store");
            ApiAuthErrorHandlers.tooManyRequests(response, decision.retryAfterSeconds());
            return;
        }
        chain.doFilter(request, response);
    }

    private Policy policy(HttpServletRequest request) {
        String path = path(request);
        if (auth.enabled() && "POST".equals(request.getMethod())
                && AuthRateLimitFilter.LIMITED.contains(path)) {
            return new Policy("credential." + path.substring("/api/".length()).replace('/', '.'),
                    auth.requests(), auth.window());
        }
        if ("POST".equals(request.getMethod()) && path.equals("/api/auth/guest")) {
            return new Policy("public.guest", properties.guestRequests(), WINDOW);
        }
        if (read(request) && path.startsWith("/api/media/")) {
            return new Policy("public.media", properties.mediaReads(), WINDOW);
        }
        return new Policy(read(request) ? "public.read" : "public.write",
                read(request) ? properties.reads() : properties.writes(), WINDOW);
    }

    private boolean trustedFrontendRead(HttpServletRequest request) {
        if (!read(request) || !path(request).startsWith("/api/public/") || frontendSecret.isBlank()) {
            return false;
        }
        var values = request.getHeaders(FrontendKeyAuthenticationFilter.HEADER);
        if (values == null || !values.hasMoreElements()) {
            return false;
        }
        String provided = values.nextElement();
        return !values.hasMoreElements() && MessageDigest.isEqual(
                provided.getBytes(StandardCharsets.UTF_8),
                frontendSecret.getBytes(StandardCharsets.UTF_8));
    }

    private String hash(String identity) {
        try {
            Mac mac = Mac.getInstance("HmacSHA256");
            mac.init(hashKey);
            return HexFormat.of().formatHex(mac.doFinal(
                    ("public-rate-limit:v1\n" + identity).getBytes(StandardCharsets.UTF_8)));
        } catch (GeneralSecurityException failure) {
            throw new IllegalStateException("Cannot hash public rate-limit identity", failure);
        }
    }

    private static boolean hasProof(HttpServletRequest request) {
        return request.getHeader(ClientAddressProof.IP) != null
                || request.getHeader(ClientAddressProof.TIME) != null
                || request.getHeader(ClientAddressProof.SIGNATURE) != null;
    }

    private static boolean read(HttpServletRequest request) {
        return "GET".equals(request.getMethod()) || "HEAD".equals(request.getMethod());
    }

    private static String path(HttpServletRequest request) {
        return request.getRequestURI().substring(request.getContextPath().length());
    }

    private static void write(HttpServletResponse response, int status, String code, String message)
            throws IOException {
        response.setStatus(status);
        response.setHeader("Cache-Control", "no-store");
        response.setContentType("application/json");
        response.setCharacterEncoding(StandardCharsets.UTF_8.name());
        response.getWriter().write("{\"code\":\"" + code + "\",\"message\":\"" + message + "\"}");
    }

    private record Policy(String name, int requests, Duration window) {}
}
