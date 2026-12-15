package com.example.demo.security.internal.config;

import com.example.demo.shared.web.IntegrationIpCooldown;
import jakarta.servlet.Filter;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletRequestWrapper;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.net.InetAddress;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.time.Duration;
import java.time.Instant;
import java.util.HexFormat;
import java.util.Locale;
import java.util.Optional;
import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.dao.DataAccessException;
import org.springframework.stereotype.Component;
import org.springframework.transaction.TransactionException;
import org.springframework.web.filter.OncePerRequestFilter;

@Component
@EnableConfigurationProperties(IntegrationCooldownProperties.class)
class IntegrationIpCooldownService implements IntegrationIpCooldown {

    private static final Logger log = LoggerFactory.getLogger(IntegrationIpCooldownService.class);
    private static final Duration WINDOW = Duration.ofMinutes(5);
    private final IntegrationCooldownProperties properties;
    private final PublicRateLimitProperties publicProperties;
    private final SharedRateLimiter limiter;
    private final SecretKeySpec hashKey;

    IntegrationIpCooldownService(IntegrationCooldownProperties properties,
            PublicRateLimitProperties publicProperties, SharedRateLimiter limiter) {
        this.properties = properties;
        this.publicProperties = publicProperties;
        this.limiter = limiter;
        this.hashKey = properties.enabled()
                ? new SecretKeySpec(properties.hashKey().getBytes(StandardCharsets.UTF_8),
                        "HmacSHA256")
                : null;
    }

    @Override
    public Filter filter(Channel channel, boolean credentialsConfigured) {
        return new OncePerRequestFilter() {
            @Override
            protected String getAlreadyFilteredAttributeName() {
                return IntegrationIpCooldownService.class.getName() + "." + channel;
            }

            @Override
            protected boolean shouldNotFilter(HttpServletRequest request) {
                String path = request.getRequestURI().substring(request.getContextPath().length());
                return !properties.enabled() || !credentialsConfigured
                        || (channel == Channel.STRIPE
                            && (!"POST".equals(request.getMethod())
                                || !"/api/public/payments/stripe/webhook".equals(path)));
            }

            @Override
            protected void doFilterInternal(HttpServletRequest request,
                    HttpServletResponse response, FilterChain chain)
                    throws ServletException, IOException {
                var ip = clientIp(request);
                if (ip.isEmpty()) {
                    evidence(channel, "IP_UNAVAILABLE", null, 0);
                    deny(response, channel, false, 0);
                    return;
                }
                String subject = hash(ip.get());
                String policy = channel.name().toLowerCase(Locale.ROOT);
                SharedRateLimiter.Decision decision;
                try {
                    decision = limiter.checkCooldown(policy, subject, WINDOW);
                } catch (DataAccessException | TransactionException failure) {
                    evidence(channel, "STORE_UNAVAILABLE", subject, 0);
                    deny(response, channel, false, 0);
                    return;
                }
                if (!decision.allowed()) {
                    evidence(channel, "BLOCKED", subject, decision.retryAfterSeconds());
                    deny(response, channel, true, decision.retryAfterSeconds());
                    return;
                }

                request.removeAttribute(REJECTED_ATTRIBUTE);
                try {
                    chain.doFilter(request, response);
                } finally {
                    if (IntegrationIpCooldown.wasRejected(request)) {
                        try {
                            var blocked = limiter.startCooldown(policy, subject, WINDOW);
                            evidence(channel, "CREDENTIALS_REJECTED", subject,
                                    blocked.retryAfterSeconds());
                        } catch (DataAccessException | TransactionException failure) {
                            // Preserve the integration's original rejection response.
                            evidence(channel, "REJECTION_PERSISTENCE_FAILED", subject, 0);
                        }
                    }
                }
            }
        };
    }

    private Optional<String> clientIp(HttpServletRequest request) {
        if (request.getHeader(ClientAddressProof.IP) != null
                || request.getHeader(ClientAddressProof.TIME) != null
                || request.getHeader(ClientAddressProof.SIGNATURE) != null) {
            // An invalid proof must never fall back to caller-controlled forwarding text.
            return ClientAddressProof.verify(request, publicProperties.proofSecret(), Instant.now());
        }
        // FRAMEWORK forwarding hides these headers on its wrapper. Read only the
        // original forwarding evidence, then apply our explicitly configured hop.
        // Do not use getRemoteAddr(): Spring can derive it from an untrusted prefix.
        HttpServletRequest original = request;
        while (original instanceof HttpServletRequestWrapper wrapper) {
            original = (HttpServletRequest) wrapper.getRequest();
        }
        var headers = original.getHeaders("X-Forwarded-For");
        if (headers == null || !headers.hasMoreElements()) {
            return Optional.empty();
        }
        String forwarded = headers.nextElement();
        if (headers.hasMoreElements() || forwarded.length() > 2048) {
            return Optional.empty();
        }
        String[] entries = forwarded.split(",", -1);
        int position = properties.forwardedIpPositionFromRight();
        if (entries.length > 32 || entries.length < position || position == 0) {
            return Optional.empty();
        }
        String candidate = entries[entries.length - position].strip();
        if (candidate.isEmpty() || candidate.length() > 64 || candidate.contains("%")) {
            return Optional.empty();
        }
        try {
            // Literal parsing performs no DNS lookup and normalizes equivalent IPv6 spellings.
            return Optional.of(InetAddress.ofLiteral(candidate).getHostAddress());
        } catch (IllegalArgumentException invalid) {
            return Optional.empty();
        }
    }

    private String hash(String ip) {
        try {
            Mac mac = Mac.getInstance("HmacSHA256");
            mac.init(hashKey);
            return HexFormat.of().formatHex(mac.doFinal(
                    ("integration-ip:v1\n" + ip).getBytes(StandardCharsets.UTF_8)));
        } catch (GeneralSecurityException failure) {
            throw new IllegalStateException("Cannot hash integration client address", failure);
        }
    }

    private static void evidence(Channel channel, String outcome, String subject, long retry) {
        log.atInfo()
                .addKeyValue("event", "integration_credential_protection")
                .addKeyValue("integration", channel.name())
                .addKeyValue("outcome", outcome)
                .addKeyValue("ip_hash", subject)
                .addKeyValue("retry_after_seconds", retry)
                .log("Integration credential protection");
    }

    private static void deny(HttpServletResponse response, Channel channel,
            boolean blocked, long retry) throws IOException {
        response.setHeader("Cache-Control", "no-store");
        response.setContentType("application/json");
        response.setCharacterEncoding(StandardCharsets.UTF_8.name());
        if (blocked) {
            response.setHeader("Retry-After", Long.toString(retry));
        }
        if (channel == Channel.STRIPE) {
            response.setStatus(blocked ? 429 : 503);
            response.getWriter().write("{\"error\":\"Request temporarily unavailable\"}");
        } else {
            response.setStatus(200);
            response.getWriter().write(blocked
                    ? "{\"errorCode\":\"AUTHORIZATION_FAILURE\","
                        + "\"errorMessage\":\"Invalid or missing credentials\"}"
                    : "{\"errorCode\":\"INTERNAL_SYSTEM_FAILURE\","
                        + "\"errorMessage\":\"Request temporarily unavailable\"}");
        }
    }
}
