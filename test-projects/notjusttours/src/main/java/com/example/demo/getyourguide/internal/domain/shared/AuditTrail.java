package com.example.demo.getyourguide.internal.domain.shared;

import java.time.Instant;
import java.util.UUID;

/** Creation and latest-edit audit; values are supplied by the caller. */
public record AuditTrail(
        UUID createdBy,
        Instant createdAt,
        UUID updatedBy,
        Instant updatedAt) {
}

