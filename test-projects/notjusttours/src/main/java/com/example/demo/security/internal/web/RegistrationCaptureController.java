package com.example.demo.security.internal.web;

import com.example.demo.security.CurrentAdmin;
import com.example.demo.security.UserRole;
import com.example.demo.security.internal.config.RegistrationLoggingProperties;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.springframework.http.CacheControl;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

@RestController
@RequestMapping("/api/admin/registration-security")
class RegistrationCaptureController {

    private final JdbcTemplate jdbc;
    private final RegistrationLoggingProperties logging;

    RegistrationCaptureController(JdbcTemplate jdbc, RegistrationLoggingProperties logging) {
        this.jdbc = jdbc;
        this.logging = logging;
    }

    @GetMapping("/capture")
    @Transactional(readOnly = true, timeout = 3)
    public ResponseEntity<CaptureStatus> status() {
        return response();
    }

    @PostMapping("/capture/start")
    @Transactional(timeout = 3)
    public ResponseEntity<CaptureStatus> start(@CurrentAdmin UserRole.AdminRole actor) {
        if (!logging.enabled()) {
            throw new ResponseStatusException(HttpStatus.CONFLICT,
                    "Enable registration logging before starting detailed capture.");
        }
        List<Window> changed = jdbc.query("""
                update registration_capture
                set capture_id = ?, started_by = ?,
                    started_at = statement_timestamp(),
                    expires_at = statement_timestamp() + interval '15 minutes'
                where singleton and expires_at <= statement_timestamp()
                returning capture_id, expires_at
                """, (rs, index) -> new Window(rs.getObject("capture_id", UUID.class),
                        rs.getTimestamp("expires_at").toInstant()),
                UUID.randomUUID(), actor.id());
        if (!changed.isEmpty()) {
            audit("STARTED", actor.id(), changed.getFirst());
        }
        return response();
    }

    @PostMapping("/capture/stop")
    @Transactional(timeout = 3)
    public ResponseEntity<CaptureStatus> stop(@CurrentAdmin UserRole.AdminRole actor,
            @Valid @RequestBody StopCapture input) {
        List<Window> changed = jdbc.query("""
                update registration_capture
                set expires_at = statement_timestamp()
                where singleton and capture_id = ?
                  and expires_at > statement_timestamp()
                returning capture_id, expires_at
                """, (rs, index) -> new Window(rs.getObject("capture_id", UUID.class),
                        rs.getTimestamp("expires_at").toInstant()), input.captureId());
        if (!changed.isEmpty()) {
            audit("STOPPED", actor.id(), changed.getFirst());
        }
        return response();
    }

    @GetMapping("/attempts/{id}/details")
    @Transactional(readOnly = true, timeout = 3)
    public ResponseEntity<DetailResponse> details(@PathVariable UUID id) {
        List<Details> rows = jdbc.query("""
                select capture_id, captured_at, client_ip, user_agent, accept_language
                from registration_attempt_details
                where attempt_id = ?
                  and captured_at > statement_timestamp() - interval '7 days'
                """, (rs, index) -> new Details(
                        rs.getObject("capture_id", UUID.class),
                        rs.getTimestamp("captured_at").toInstant(),
                        rs.getString("client_ip"), rs.getString("user_agent"),
                        rs.getString("accept_language")), id);
        return ResponseEntity.ok().cacheControl(CacheControl.noStore())
                .body(new DetailResponse(rows.isEmpty() ? null : rows.getFirst()));
    }

    private void audit(String action, UUID actor, Window window) {
        jdbc.update("""
                insert into registration_capture_events
                    (id, capture_id, action, actor_id, expires_at)
                values (?, ?, ?, ?, ?)
                """, UUID.randomUUID(), window.captureId(), action, actor,
                java.sql.Timestamp.from(window.expiresAt()));
    }

    private ResponseEntity<CaptureStatus> response() {
        List<CaptureEvent> events = jdbc.query("""
                select capture_id, action, actor_id, occurred_at
                from registration_capture_events
                order by occurred_at desc, id desc limit 10
                """, (rs, index) -> new CaptureEvent(
                        rs.getObject("capture_id", UUID.class), rs.getString("action"),
                        rs.getObject("actor_id", UUID.class),
                        rs.getTimestamp("occurred_at").toInstant()));
        CaptureStatus state = jdbc.queryForObject("""
                select capture_id, started_at, expires_at, started_by,
                       expires_at > statement_timestamp() as active,
                       statement_timestamp() as checked_at
                from registration_capture where singleton
                """, (rs, index) -> new CaptureStatus(
                        logging.enabled(), rs.getBoolean("active"),
                        rs.getObject("capture_id", UUID.class),
                        rs.getTimestamp("started_at").toInstant(),
                        rs.getTimestamp("expires_at").toInstant(),
                        rs.getObject("started_by", UUID.class),
                        rs.getTimestamp("checked_at").toInstant(), events));
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(state);
    }

    private record Window(UUID captureId, Instant expiresAt) {}
    public record StopCapture(@NotNull UUID captureId) {}
    public record CaptureEvent(UUID captureId, String action, UUID actorId, Instant occurredAt) {}
    public record CaptureStatus(boolean loggingEnabled, boolean active, UUID captureId,
            Instant startedAt, Instant expiresAt, UUID startedBy, Instant checkedAt,
            List<CaptureEvent> events) {}
    public record Details(UUID captureId, Instant capturedAt, String clientIp,
            String userAgent, String acceptLanguage) {}
    public record DetailResponse(Details details) {}
}
