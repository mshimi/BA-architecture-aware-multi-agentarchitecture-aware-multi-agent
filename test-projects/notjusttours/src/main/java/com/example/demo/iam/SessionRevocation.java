package com.example.demo.iam;

import java.time.Instant;
import java.util.Optional;
import java.util.UUID;

/**
 * The revocation half of session management — how a signed token can die before its {@code exp}.
 *
 * <p>The model is one cut per account, not a denylist: {@code users.sessions_not_before} names the moment
 * before which no session may have started. A token carries when its session began ({@code sst}); the
 * validator compares the two on every request. Logout, a password change, and every disabling state move
 * (deactivate / suspend / delete) advance the cut; a fresh sign-in starts after it and is untouched.
 *
 * <p>One cut instead of a per-token {@code jti} denylist because it answers the questions this platform
 * actually has — "log me out", "this account is compromised", "this operator is gone" — with one indexed
 * read and no growing table. What it cannot express is revoking ONE device while keeping another; the day
 * that is needed, this port grows a denylist beside the cut.
 *
 * <p>Implemented in {@code iam}; consumed by the {@code security} module's token validator and logout.
 */
public interface SessionRevocation {

    /** End every session, subject to the read cache's propagation delay. Unknown id = no-op. */
    void endAllSessions(UUID userId);

    /**
     * The account's revocation cut, empty when no session was ever ended — or when the id names no
     * account at all (the caller cannot tell the two apart, and must not: this is read on EVERY request,
     * and answering "unknown" differently would make the validator a user-enumeration oracle).
     *
     * <p>Served through a seconds-scale cache: a cut may take up to that long to bite on instances that
     * did not perform it. The bound is the cache TTL, not the token TTL.
     */
    Optional<Instant> sessionsNotBefore(UUID userId);

    /**
     * One snapshot of the account's revocation cut and permanent-removal marker. A removed account
     * cannot start or renew a session, regardless of its token timestamps. Unknown IDs remain distinct
     * from known removals so development principals without an account keep their existing behavior.
     * The same seconds-scale cache bound applies to both values.
     */
    default State state(UUID userId) {
        return new State(sessionsNotBefore(userId).orElse(null), false);
    }

    record State(Instant sessionsNotBefore, boolean permanentlyRemoved) {}
}
