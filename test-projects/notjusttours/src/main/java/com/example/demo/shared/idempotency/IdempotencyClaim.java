package com.example.demo.shared.idempotency;

import com.example.demo.shared.domain.Ids;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;
import java.time.Instant;
import java.util.UUID;
import lombok.AccessLevel;
import lombok.NoArgsConstructor;

/**
 * One claimed command — a row of {@code idempotency_claims}, written inside the claiming operation's own
 * transaction so a rollback releases the key (a retry after a genuine failure must not be locked out; only
 * a repeat of a SUCCEEDED command is). Permanent rows, no TTL: a UUID key per admin/desk action is trivial
 * volume, and a claims table that forgets is a claims table that lies.
 */
@Entity
@Table(name = "idempotency_claims",
        uniqueConstraints = @UniqueConstraint(name = "uq_idempotency_claims",
                columnNames = {"scope", "claim_key"}))
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class IdempotencyClaim {

    @Id
    private UUID id;

    /** The endpoint family the key belongs to — keys never collide across scopes. */
    @Column(name = "scope", nullable = false, length = 100)
    private String scope;

    /** The client-minted key: same on a retry of the same button press, fresh for a new action. */
    @Column(name = "claim_key", nullable = false, length = 200)
    private String key;

    /** Who claimed it — for forensics, not for uniqueness. */
    @Column(name = "actor_id")
    private UUID actorId;

    @Column(name = "claimed_at", nullable = false)
    private Instant claimedAt;

    static IdempotencyClaim of(String scope, String key, UUID actorId) {
        IdempotencyClaim claim = new IdempotencyClaim();
        claim.id = Ids.newId();
        claim.scope = scope;
        claim.key = key;
        claim.actorId = actorId;
        claim.claimedAt = Instant.now();
        return claim;
    }
}
