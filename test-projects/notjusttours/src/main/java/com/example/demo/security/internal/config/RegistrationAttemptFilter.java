package com.example.demo.security.internal.config;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.HexFormat;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import javax.sql.DataSource;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.dao.DataAccessException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.TransactionException;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.web.filter.OncePerRequestFilter;

/** Observes registration-capable endpoints. Never reads, buffers or logs a request body. */
@Component
public class RegistrationAttemptFilter extends OncePerRequestFilter {

    private static final Logger log = LoggerFactory.getLogger(RegistrationAttemptFilter.class);
    private static final String ATTRIBUTE = RegistrationAttemptFilter.class.getName() + ".attempt";
    private static final Map<String, String> SOURCES = Map.of(
            "/api/auth/register", "EMAIL",
            "/api/auth/google", "GOOGLE",
            "/api/auth/apple", "APPLE",
            "/api/auth/facebook", "FACEBOOK");
    private final RegistrationLoggingProperties properties;
    private final PublicRateLimitProperties publicProperties;
    private final JdbcTemplate jdbc;
    private final TransactionTemplate transactions;
    private final SecretKeySpec hashKey;

    @Autowired
    RegistrationAttemptFilter(RegistrationLoggingProperties properties,
            PublicRateLimitProperties publicProperties, DataSource dataSource,
            PlatformTransactionManager manager) {
        this(properties, publicProperties, new JdbcTemplate(dataSource), manager);
    }

    RegistrationAttemptFilter(RegistrationLoggingProperties properties,
            PublicRateLimitProperties publicProperties, JdbcTemplate jdbc,
            PlatformTransactionManager manager) {
        this.properties = properties;
        this.publicProperties = publicProperties;
        this.jdbc = jdbc;
        this.transactions = new TransactionTemplate(manager);
        transactions.setPropagationBehavior(TransactionDefinition.PROPAGATION_REQUIRES_NEW);
        transactions.setTimeout(2);
        this.hashKey = properties.enabled()
                ? new SecretKeySpec(properties.hashKey().getBytes(StandardCharsets.UTF_8), "HmacSHA256")
                : null;
    }

    @Override
    protected boolean shouldNotFilter(HttpServletRequest request) {
        return !properties.enabled() || !"POST".equals(request.getMethod())
                || !SOURCES.containsKey(
                    request.getRequestURI().substring(request.getContextPath().length()));
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response,
            FilterChain chain) throws ServletException, IOException {
        String ip = ClientAddressProof.verify(
                request, publicProperties.proofSecret(), Instant.now()).orElse(null);
        String agent = bounded(request.getHeader("User-Agent"), 512);
        String language = bounded(request.getHeader("Accept-Language"), 256);
        String client = agent.isEmpty() && language.isEmpty()
                ? null : agent.length() + ":" + agent + language;
        String source = SOURCES.get(request.getRequestURI().substring(request.getContextPath().length()));
        Attempt attempt = new Attempt(hash("ip", ip), hash("client", client), ip, agent, language, source);
        request.setAttribute(ATTRIBUTE, attempt);
        boolean completed = false;
        try {
            chain.doFilter(request, response);
            completed = true;
        } finally {
            request.removeAttribute(ATTRIBUTE);
            record(attempt, completed ? response.getStatus() : 500);
        }
    }

    /** Called only after ordinary MVC body parsing. The honeypot value is immediately discarded. */
    public void observeInput(HttpServletRequest request, String email, String company) {
        if (!(request.getAttribute(ATTRIBUTE) instanceof Attempt attempt)) {
            return;
        }
        if (email != null && email.length() <= 1024) {
            String normalized = email.trim().toLowerCase(Locale.ROOT);
            if (!normalized.isEmpty() && normalized.length() <= 254) {
                attempt.emailHash = hash("email", normalized);
            }
        }
        attempt.honeypotFilled = company == null ? null : !company.isBlank();
    }

    public void observeCreated(HttpServletRequest request, UUID userId, boolean verificationRequired) {
        if (request.getAttribute(ATTRIBUTE) instanceof Attempt attempt) {
            attempt.userId = userId;
            attempt.verificationRequired = verificationRequired;
        }
    }

    public void observeSignedIn(HttpServletRequest request, UUID userId) {
        if (request.getAttribute(ATTRIBUTE) instanceof Attempt attempt) {
            attempt.userId = userId;
            attempt.returningUser = true;
        }
    }

    private void record(Attempt attempt, int status) {
        long duration = Math.max(0, (System.nanoTime() - attempt.startedNanos) / 1_000_000);
        String outcome = status >= 500 ? "ERROR"
                : status == 429 ? "RATE_LIMITED"
                : status == 400 || status == 422 ? "INVALID"
                : status >= 400 ? "REJECTED"
                : status == 201 && attempt.userId != null ? "CREATED"
                : status == 200 && attempt.returningUser ? "SIGNED_IN" : "OTHER";

        // Production's structured console logging sends this event to Cloud Logging.
        log.atInfo()
                .addKeyValue("event", "registration_attempt")
                .addKeyValue("attempt_id", attempt.id)
                .addKeyValue("source", attempt.source)
                .addKeyValue("http_status", status)
                .addKeyValue("outcome", outcome)
                .addKeyValue("duration_ms", duration)
                .addKeyValue("ip_hash", attempt.ipHash)
                .addKeyValue("client_hash", attempt.clientHash)
                .addKeyValue("email_hash", attempt.emailHash)
                .addKeyValue("user_id", attempt.userId)
                .addKeyValue("verification_required", attempt.verificationRequired)
                .addKeyValue("honeypot_filled", attempt.honeypotFilled)
                .log("Registration attempt completed");

        try {
            transactions.executeWithoutResult(transaction -> {
                jdbc.update("""
                    insert into registration_attempts
                        (id, occurred_at, duration_ms, http_status, outcome, ip_hash,
                         client_hash, email_hash, user_id, verification_required, honeypot_filled, source)
                    values (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
                    """,
                    attempt.id, OffsetDateTime.ofInstant(attempt.startedAt, ZoneOffset.UTC),
                    duration, status, outcome, attempt.ipHash, attempt.clientHash,
                    attempt.emailHash, attempt.userId, attempt.verificationRequired,
                    attempt.honeypotFilled, attempt.source);
                // Raw details never enter the structured application log.
                // The database window is authoritative across every app instance.
                jdbc.update("""
                        insert into registration_attempt_details
                            (attempt_id, capture_id, captured_at, client_ip, user_agent, accept_language)
                        select ?, c.capture_id, clock_timestamp(), ?, ?, ?
                        from registration_capture c
                        where c.singleton and c.expires_at > clock_timestamp()
                        for share of c
                        """, attempt.id, attempt.clientIp, attempt.userAgent, attempt.acceptLanguage);
            });
        } catch (DataAccessException | TransactionException failure) {
            // The structured event survives a database failure. Do not change the registration result.
            log.atError()
                    .addKeyValue("event", "registration_attempt_persistence_failed")
                    .addKeyValue("attempt_id", attempt.id)
                    .addKeyValue("failure_type", failure.getClass().getSimpleName())
                    .log("Could not persist registration evidence");
        }
    }

    private String hash(String purpose, String value) {
        if (value == null) {
            return null;
        }
        try {
            Mac mac = Mac.getInstance("HmacSHA256");
            mac.init(hashKey);
            return HexFormat.of().formatHex(mac.doFinal(
                    ("registration:v1\n" + purpose + "\n" + value).getBytes(StandardCharsets.UTF_8)));
        } catch (GeneralSecurityException failure) {
            throw new IllegalStateException("Cannot hash registration evidence", failure);
        }
    }

    private static String bounded(String value, int maximum) {
        return value == null ? "" : value.substring(0, Math.min(value.length(), maximum));
    }

    private static final class Attempt {
        final UUID id = UUID.randomUUID();
        final Instant startedAt = Instant.now();
        final long startedNanos = System.nanoTime();
        final String ipHash;
        final String clientHash;
        final String clientIp;
        final String userAgent;
        final String acceptLanguage;
        final String source;
        boolean returningUser;
        String emailHash;
        UUID userId;
        Boolean verificationRequired;
        Boolean honeypotFilled;

        Attempt(String ipHash, String clientHash, String clientIp,
                String userAgent, String acceptLanguage, String source) {
            this.ipHash = ipHash;
            this.clientHash = clientHash;
            this.clientIp = clientIp;
            this.userAgent = userAgent;
            this.acceptLanguage = acceptLanguage;
            this.source = source;
        }
    }
}
