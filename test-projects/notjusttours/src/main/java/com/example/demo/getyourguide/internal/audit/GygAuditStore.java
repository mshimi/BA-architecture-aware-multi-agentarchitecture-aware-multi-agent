package com.example.demo.getyourguide.internal.audit;

import java.sql.Timestamp;
import java.util.List;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.support.TransactionTemplate;
import tools.jackson.databind.json.JsonMapper;

/** Database writes belong exclusively to the consumer; return only after the batch commits. */
class GygAuditStore {
    private final JdbcTemplate jdbc;
    private final TransactionTemplate transaction;
    private final JsonMapper mapper = JsonMapper.builder().build();

    GygAuditStore(JdbcTemplate jdbc, PlatformTransactionManager transactions) {
        this.jdbc = jdbc;
        transaction = new TransactionTemplate(transactions);
        transaction.setPropagationBehavior(TransactionDefinition.PROPAGATION_REQUIRES_NEW);
        transaction.setTimeout(15);
    }

    void save(List<GygRequestAuditEvent> events) {
        if (events.isEmpty()) return;
        var rows = events.stream().map(e -> new Object[]{e.id(), Timestamp.from(e.occurredAt()), e.environment().name(),
                e.method(), e.endpoint(), e.httpStatus(), e.errorCode(), e.unhandledFailure(), e.durationNanos(),
                reference(e, "productId"), reference(e, "bookingReference"), reference(e, "gygBookingReference"),
                reference(e, "reservationReference"), mapper.writeValueAsString(e)}).toList();
        transaction.executeWithoutResult(status -> {
            jdbc.queryForList("select pg_advisory_xact_lock_shared(474947, 1)");
            // Keep concurrent push delivery parallel, but serialize it against manual date-range cleanup.
            var remaining = rows.stream().filter(row -> !Boolean.TRUE.equals(jdbc.queryForObject(
                    "select exists(select 1 from gyg_audit_deleted_events where event_id=?)", Boolean.class, row[0]))).toList();
            if (remaining.isEmpty()) return;
            jdbc.batchUpdate("""
                insert into gyg_request_audit
                (id,occurred_at,environment,method,endpoint,http_status,error_code,unhandled_failure,duration_nanos,
                 product_id,booking_reference,gyg_booking_reference,reservation_reference,event)
                values (?,?,?,?,?,?,?,?,?,?,?,?,?,cast(? as jsonb)) on conflict(id) do nothing
                """, remaining);
        });
    }

    private String reference(GygRequestAuditEvent event, String key) {
        if (event.pathVariables().containsKey(key)) return event.pathVariables().get(key);
        if (event.query().containsKey(key)) return event.query().get(key);
        for (var body : List.of(event.request(), event.response())) {
            if (body.json() == null) continue;
            var data = mapper.readTree(body.json()).path("data");
            var value = data.path(key);
            if (value.isMissingNode()) value = data.path("productDetails").path(key);
            if (value.isString() && !value.asString().startsWith("[")) return value.asString();
        }
        return null;
    }
}
