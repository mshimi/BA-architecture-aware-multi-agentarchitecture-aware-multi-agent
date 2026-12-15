package com.example.demo.getyourguide.internal.audit;

import com.example.demo.getyourguide.internal.domain.shared.ChannelEnvironment;
import java.time.Instant;
import java.util.Map;
import java.util.UUID;

/** Immutable, versioned transport value. Only sanitized snapshots may cross the delivery boundary. */
public record GygRequestAuditEvent(
        int schemaVersion, UUID id, Instant occurredAt, ChannelEnvironment environment,
        String method, String endpoint, Map<String, String> query, Map<String, String> pathVariables, int httpStatus,
        String errorCode, long durationNanos, boolean unhandledFailure,
        Body request, Body response) {

    public GygRequestAuditEvent {
        query = Map.copyOf(query);
        pathVariables = Map.copyOf(pathVariables);
    }

    /** Request byte count is a lower bound when TOO_LARGE, since the servlet cache stops at its limit. */
    public record Body(BodyState state, String json, long observedBytes) {}

    public enum BodyState { EMPTY, JSON, NOT_READ, TOO_LARGE, INVALID_JSON, NON_JSON }

    /**
     * Implemented by the durable transport in the next step, not by a database repository or a
     * transactional Spring event listener. A successful return must mean the transport accepted it.
     */
    @FunctionalInterface
    public interface Delivery {
        void publish(GygRequestAuditEvent event);
    }
}
