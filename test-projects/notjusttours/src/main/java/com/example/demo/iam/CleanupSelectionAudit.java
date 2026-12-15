package com.example.demo.iam;

import java.time.Instant;
import java.util.UUID;

/** Implementations must record confirmation in the caller's transaction. */
public interface CleanupSelectionAudit {

    void confirmed(Confirmation confirmation);

    record Confirmation(
            UUID selectionId,
            UUID actorId,
            long selectedCount,
            Instant searchAsOf,
            int createdWithinHours,
            int minimumAgeHours,
            Instant confirmedAt) {}
}
