package com.example.demo.security.internal.web;

import com.example.demo.iam.SignupSource;
import com.example.demo.security.internal.config.RegistrationLoggingProperties;
import com.example.demo.shared.domain.time.BusinessTime;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.UUID;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.CacheControl;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

@RestController
@RequestMapping("/api/admin/registration-security")
class RegistrationSecurityController {

    private final NamedParameterJdbcTemplate jdbc;
    private final RegistrationLoggingProperties logging;
    private final Clock clock;

    RegistrationSecurityController(NamedParameterJdbcTemplate jdbc,
            RegistrationLoggingProperties logging, Clock clock) {
        this.jdbc = jdbc;
        this.logging = logging;
        this.clock = clock;
    }

    @GetMapping("/attempts")
    @Transactional(readOnly = true, timeout = 3)
    public ResponseEntity<AttemptPage> list(
            @RequestParam(required = false) SignupSource source,
            @RequestParam(required = false) Outcome outcome,
            @RequestParam(required = false) Boolean honeypotFilled,
            @RequestParam(required = false) String ipHash,
            @RequestParam(required = false) String clientHash,
            @RequestParam(required = false) String emailHash,
            @RequestParam(required = false) UUID userId,
            @RequestParam(required = false)
            @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
            @RequestParam(required = false)
            @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate till,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "25") int size) {
        LocalDate today = BusinessTime.today(clock);
        LocalDate end = till == null ? today : till;
        LocalDate start = from == null ? end.minusDays(userId == null ? 6 : 89) : from;
        long days = ChronoUnit.DAYS.between(start, end);
        if (days < 0 || days > 89 || end.isAfter(today)
                || page < 0 || page > 1000 || size < 1 || size > 100) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                    "Use a date range of at most 90 days, page 0–1000 and size 1–100.");
        }
        var parameters = new MapSqlParameterSource()
                .addValue("from", start.atStartOfDay(BusinessTime.ZONE).toOffsetDateTime())
                .addValue("until", end.plusDays(1).atStartOfDay(BusinessTime.ZONE).toOffsetDateTime())
                .addValue("limit", size).addValue("offset", page * size);
        StringBuilder where = new StringBuilder(" where occurred_at >= :from and occurred_at < :until");
        if (userId != null) {
            where.append(" and user_id = :userId");
            parameters.addValue("userId", userId);
        }
        if (source != null) {
            where.append(" and source = :source");
            parameters.addValue("source", source.name());
        }
        if (outcome != null) {
            where.append(" and outcome = :outcome");
            parameters.addValue("outcome", outcome.name());
        }
        if (honeypotFilled != null) {
            where.append(" and honeypot_filled = :honeypot");
            parameters.addValue("honeypot", honeypotFilled);
        }
        addHash(where, parameters, "ip_hash", "ipHash", ipHash);
        addHash(where, parameters, "client_hash", "clientHash", clientHash);
        addHash(where, parameters, "email_hash", "emailHash", emailHash);
        Long total = jdbc.queryForObject("select count(*) from registration_attempts" + where,
                parameters, Long.class);
        List<AttemptRow> rows = jdbc.query("""
                select id, occurred_at, duration_ms, http_status, outcome,
                       ip_hash, client_hash, email_hash, user_id,
                       verification_required, honeypot_filled, source
                from registration_attempts
                """ + where + " order by occurred_at desc, id desc limit :limit offset :offset",
                parameters, (rs, index) -> new AttemptRow(
                        rs.getObject("id", UUID.class),
                        rs.getTimestamp("occurred_at").toInstant(),
                        rs.getLong("duration_ms"), rs.getInt("http_status"),
                        rs.getString("outcome"), rs.getString("ip_hash"),
                        rs.getString("client_hash"), rs.getString("email_hash"),
                        rs.getObject("user_id", UUID.class),
                        rs.getObject("verification_required", Boolean.class),
                        rs.getObject("honeypot_filled", Boolean.class), rs.getString("source")));
        return ResponseEntity.ok().cacheControl(CacheControl.noStore())
                .body(new AttemptPage(rows, page, size, total == null ? 0 : total, logging.enabled()));
    }

    private static void addHash(StringBuilder where, MapSqlParameterSource parameters,
            String column, String name, String value) {
        if (value == null) return;
        if (!value.matches("[0-9a-f]{64}")) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Invalid correlation identifier.");
        }
        // Column and parameter names are fixed by the caller above; values are always bound.
        where.append(" and ").append(column).append(" = :").append(name);
        parameters.addValue(name, value);
    }

    public enum Outcome { CREATED, SIGNED_IN, RATE_LIMITED, REJECTED, INVALID, ERROR, OTHER }

    public record AttemptRow(UUID id, Instant occurredAt, long durationMs, int httpStatus,
            String outcome, String ipHash, String clientHash, String emailHash, UUID userId,
            Boolean verificationRequired, Boolean honeypotFilled, String source) {}

    public record AttemptPage(List<AttemptRow> items, int page, int size, long total,
            boolean loggingEnabled) {}
}
