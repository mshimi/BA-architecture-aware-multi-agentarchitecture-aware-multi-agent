package com.example.demo.getyourguide.internal.audit;

import com.example.demo.getyourguide.internal.domain.shared.ChannelEnvironment;
import com.example.demo.shared.Page;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.Optional;
import java.util.UUID;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.databind.json.JsonMapper;

/** Reads remain available when capture is disabled. List queries never load the JSON payload. */
@Repository
class GygAuditQueries {
    private static final String COLUMNS = """
            id, occurred_at, recorded_at, environment, method, endpoint, http_status, error_code,
            unhandled_failure, duration_nanos, product_id, booking_reference, gyg_booking_reference, reservation_reference
            """;
    private static final String FAILED = "(http_status >= 400 or error_code is not null or unhandled_failure)";
    private final JdbcTemplate jdbc;
    private final JsonMapper mapper = JsonMapper.builder().build();

    GygAuditQueries(JdbcTemplate jdbc) { this.jdbc = jdbc; }

    enum Outcome { SUCCESS, FAILURE }

    record Search(ChannelEnvironment environment, Outcome outcome, String endpoint, String productId,
                  String reference, LocalDate from, LocalDate till, int page, int size) {
        Search {
            endpoint = filter(endpoint, 255);
            productId = filter(productId, 160);
            reference = filter(reference, 160);
            if (page < 0 || page > 1_000_000) throw new IllegalArgumentException("Page must be between 0 and 1000000");
            if (size < 1 || size > 100) throw new IllegalArgumentException("Page size must be between 1 and 100");
            if ((from != null && (from.getYear() < 1 || from.getYear() > 9999))
                    || (till != null && (till.getYear() < 1 || till.getYear() > 9999)))
                throw new IllegalArgumentException("Dates must be between years 1 and 9999");
            if (from != null && till != null && from.isAfter(till))
                throw new IllegalArgumentException("From date must not be after the through date");
        }
        private static String filter(String value, int max) {
            if (value == null || value.isBlank()) return null;
            value = value.trim();
            if (value.length() > max) throw new IllegalArgumentException("Filter is too long");
            return value;
        }
    }

    record Summary(UUID id, Instant occurredAt, Instant recordedAt, ChannelEnvironment environment,
                   String method, String endpoint, int httpStatus, String errorCode, boolean unhandledFailure,
                   double durationMs, String productId, String bookingReference, String gygBookingReference,
                   String reservationReference) {}
    record Detail(Summary summary, GygRequestAuditEvent event) {}

    @Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ)
    public Page<Summary> list(Search search) {
        var where = new StringBuilder(" where true");
        var args = new ArrayList<Object>();
        if (search.environment() != null) { where.append(" and environment = ?"); args.add(search.environment().name()); }
        if (search.outcome() != null) where.append(search.outcome() == Outcome.FAILURE ? " and " : " and not ").append(FAILED);
        if (search.endpoint() != null) { where.append(" and endpoint = ?"); args.add(search.endpoint()); }
        if (search.productId() != null) { where.append(" and product_id = ?"); args.add(search.productId()); }
        if (search.reference() != null) {
            where.append(" and (booking_reference = ? or gyg_booking_reference = ? or reservation_reference = ?)");
            for (int i = 0; i < 3; i++) args.add(search.reference());
        }
        if (search.from() != null) {
            where.append(" and occurred_at >= ?");
            args.add(Timestamp.from(search.from().atStartOfDay(ZoneOffset.UTC).toInstant()));
        }
        if (search.till() != null) {
            where.append(" and occurred_at < ?");
            args.add(Timestamp.from(search.till().plusDays(1).atStartOfDay(ZoneOffset.UTC).toInstant()));
        }
        long total = jdbc.queryForObject("select count(*) from gyg_request_audit" + where, Long.class, args.toArray());
        args.add(search.size());
        args.add((long) search.page() * search.size());
        var rows = jdbc.query("select " + COLUMNS + " from gyg_request_audit" + where
                + " order by occurred_at desc, id desc limit ? offset ?", (rs, n) -> summary(rs), args.toArray());
        return new Page<>(rows, search.page(), search.size(), total);
    }

    public Optional<Detail> find(UUID id) {
        return jdbc.query("select " + COLUMNS + ", event from gyg_request_audit where id = ?",
                (rs, n) -> new Detail(summary(rs), mapper.readValue(rs.getString("event"), GygRequestAuditEvent.class)), id)
                .stream().findFirst();
    }

    private static Summary summary(ResultSet rs) throws SQLException {
        return new Summary(rs.getObject("id", UUID.class), rs.getTimestamp("occurred_at").toInstant(),
                rs.getTimestamp("recorded_at").toInstant(), ChannelEnvironment.valueOf(rs.getString("environment")),
                rs.getString("method"), rs.getString("endpoint"), rs.getInt("http_status"), rs.getString("error_code"),
                rs.getBoolean("unhandled_failure"), rs.getLong("duration_nanos") / 1_000_000.0,
                rs.getString("product_id"), rs.getString("booking_reference"), rs.getString("gyg_booking_reference"),
                rs.getString("reservation_reference"));
    }
}
