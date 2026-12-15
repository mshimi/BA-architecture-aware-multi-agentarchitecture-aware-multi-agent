package com.example.demo.iam;

import java.time.Instant;
import java.util.UUID;

/** Records permanent removal in the caller's transaction, without copying personal data. */
public interface CleanupAccountDeletionAudit {

    void deleted(Deletion deletion);

    record Deletion(UUID selectionId, UUID actorId, UUID accountId, Instant deletedAt) {}
}
