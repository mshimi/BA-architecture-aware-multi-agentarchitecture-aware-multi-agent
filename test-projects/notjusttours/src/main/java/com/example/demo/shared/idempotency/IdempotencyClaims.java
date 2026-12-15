package com.example.demo.shared.idempotency;

import java.util.UUID;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Component;

/**
 * The shared half of the money-POST idempotency convention ({@code docs/features/idempotency-keys.md}):
 * where no domain-natural key protects an endpoint, its use case claims the client's
 * {@code Idempotency-Key} here, first thing, inside its own transaction. The unique constraint is the
 * guard; a concurrent duplicate blocks on the index until the first commits and then refuses. A rollback
 * releases the claim — retrying a failed command works, repeating a succeeded one answers
 * {@code 409 IDEMPOTENT_REPLAY} (mapped by the shared advice).
 */
@Component
public class IdempotencyClaims {

    private final IdempotencyClaimJpaRepository claims;

    IdempotencyClaims(IdempotencyClaimJpaRepository claims) {
        this.claims = claims;
    }

    /**
     * Claim {@code key} within {@code scope} for this command, or refuse because an earlier command
     * already succeeded under it.
     *
     * @throws DuplicateCommand when the key was already claimed
     */
    public void claim(String scope, String key, UUID actorId) {
        try {
            claims.saveAndFlush(IdempotencyClaim.of(scope, key, actorId));
        } catch (DataIntegrityViolationException already) {
            throw new DuplicateCommand(scope, key);
        }
    }

    /** A repeat of a command that already succeeded — the caller's earlier press did the work. */
    public static final class DuplicateCommand extends RuntimeException {
        public DuplicateCommand(String scope, String key) {
            super("This command was already performed (" + scope + ", key " + key + ")");
        }
    }
}
