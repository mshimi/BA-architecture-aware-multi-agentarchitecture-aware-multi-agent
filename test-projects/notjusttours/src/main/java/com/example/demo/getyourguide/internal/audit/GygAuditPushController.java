package com.example.demo.getyourguide.internal.audit;

import io.micrometer.core.instrument.MeterRegistry;
import jakarta.servlet.http.HttpServletRequest;
import java.io.IOException;
import java.util.Base64;
import java.util.List;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import tools.jackson.databind.json.JsonMapper;

/** Acknowledge with 204 only after the GYG-owned transaction commits; failures trigger Pub/Sub retry. */
@RestController
@ConditionalOnProperty(name = "app.getyourguide.audit.enabled", havingValue = "true")
class GygAuditPushController {
    private static final int MAX_ENVELOPE = GygPubSubAuditQueue.MAX_EVENT_BYTES * 4 / 3 + 8192;
    private final GygAuditStore store;
    private final GygAuditConfiguration.Settings settings;
    private final MeterRegistry meters;
    private final JsonMapper mapper = JsonMapper.builder().build();

    GygAuditPushController(GygAuditStore store, GygAuditConfiguration.Settings settings, MeterRegistry meters) {
        this.store = store; this.settings = settings; this.meters = meters;
    }

    @PostMapping(value = GygAuditPushSecurity.PATH, consumes = "application/json")
    ResponseEntity<Void> receive(HttpServletRequest request) throws IOException {
        GygRequestAuditEvent event;
        try {
            byte[] bytes = request.getInputStream().readNBytes(MAX_ENVELOPE + 1);
            if (bytes.length > MAX_ENVELOPE) return ResponseEntity.status(413).build();
            var envelope = mapper.readTree(bytes);
            if (!settings.subscription().equals(envelope.path("subscription").asString()))
                return ResponseEntity.badRequest().build();
            var message = envelope.path("message");
            if (message.path("messageId").asString("").isBlank()) throw new IllegalArgumentException();
            String encoded = message.path("data").asString("");
            if (encoded.isBlank() || encoded.length() > GygPubSubAuditQueue.MAX_EVENT_BYTES * 4 / 3 + 4)
                throw new IllegalArgumentException();
            byte[] decoded = Base64.getDecoder().decode(encoded);
            if (decoded.length > GygPubSubAuditQueue.MAX_EVENT_BYTES) throw new IllegalArgumentException();
            event = mapper.readValue(decoded, GygRequestAuditEvent.class);
            validate(event);
        } catch (RuntimeException invalid) {
            meters.counter("gyg.audit.rejected").increment();
            return ResponseEntity.badRequest().build();
        }
        try {
            store.save(List.of(event));
            meters.counter("gyg.audit.persisted").increment();
            return ResponseEntity.noContent().build();
        } catch (RuntimeException failure) {
            meters.counter("gyg.audit.delivery.failed").increment();
            return ResponseEntity.status(503).build();
        }
    }

    private void validate(GygRequestAuditEvent event) {
        if (event.schemaVersion() != 1 || event.id() == null || event.occurredAt() == null
                || event.environment() == null || event.method() == null || event.endpoint() == null
                || event.method().length() > 32 || event.endpoint().length() > 255
                || event.httpStatus() < 100 || event.httpStatus() > 599
                || (event.errorCode() != null && !event.errorCode().matches("[A-Z_]{1,80}"))
                || event.request() == null || event.response() == null || event.durationNanos() < 0)
            throw new IllegalArgumentException();
        for (var body : List.of(event.request(), event.response())) {
            if (body.state() == null || body.observedBytes() < 0) throw new IllegalArgumentException();
            if (body.json() != null) {
                if (body.state() != GygRequestAuditEvent.BodyState.JSON || !mapper.readTree(body.json()).isObject())
                    throw new IllegalArgumentException();
            } else if (body.state() == GygRequestAuditEvent.BodyState.JSON) throw new IllegalArgumentException();
        }
        if (java.util.stream.Stream.concat(event.query().values().stream(), event.pathVariables().values().stream())
                .anyMatch(value -> value == null || value.length() > 160)) throw new IllegalArgumentException();
    }
}
