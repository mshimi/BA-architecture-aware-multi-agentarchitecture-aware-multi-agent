package com.example.demo.iam;

import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * Module-owned checks and cleanup used by IAM's unverified-account deletion.
 * Implementations must not access another module's internal classes or delete
 * another module's records.
 */
public interface UnverifiedAccountCleanupParticipant {

    /** Stable module identifier, used to verify that required participants exist. */
    String moduleId();

    /**
     * Inspect a batch of accounts without changing data.
     * Return every requested ID, with an empty set when this module has no
     * blocking records. Reasons are stable codes, not personal data.
     * A failed lookup must throw; it must never be treated as permission to delete.
     */
    Map<UUID, Set<String>> blockingReasons(Set<UUID> accountIds);

    /**
     * Remove only this module's disposable signup data.
     * IAM calls this after locking the account and rechecking all participants.
     * Join IAM's transaction; do not commit independently or perform remote I/O.
     * Modules with only protected business records implement this as a no-op.
     */
    void deleteSignupData(UUID accountId);
}
