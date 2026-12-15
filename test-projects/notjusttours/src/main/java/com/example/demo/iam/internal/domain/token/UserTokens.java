package com.example.demo.iam.internal.domain.token;

import java.time.Duration;
import java.time.Instant;
import java.util.*;

/**
 * A non-persistent holder for one user's <em>active</em> {@link Token}s of a single {@link TokenType} — it
 * <em>acts like</em> an aggregate (reconstituted from rows, owns the issuance behaviour) but is not itself
 * an entity, mirroring {@code CurrencyCatalog}. Persisted through {@link UserTokensRepository}, which loads
 * only the user's unexpired, unconsumed tokens (the rest are irrelevant to the policy) and saves the
 * holder's {@link #members()} back.
 *
 * <p>It enforces the issuance policy used to throttle verification / reset links: a cooldown between sends
 * and a cap on the number of live tokens. With the 24h token TTL, "at most {@code max} live tokens" is
 * equivalent to "at most {@code max} sends per 24h". Time-dependent helpers take {@code now} so they stay
 * clock-free and unit-testable.
 */
public final class UserTokens {

    /** Minimum gap between two sends — throttles rapid resends. */
    private static final Duration COOLDOWN = Duration.ofSeconds(60);

    /** Cap on the number of live tokens a user may hold at once. */
    private static final int MAX_ACTIVE = 3;

    private final UUID userId;
    private final TokenType type;
    private final List<Token> activeTokens; // only unexpired + unconsumed; issue() appends the new one

    private UserTokens(UUID userId, TokenType type, List<Token> activeTokens) {
        this.userId = userId;
        this.type = type;
        this.activeTokens = new ArrayList<>(activeTokens);
    }

    /** Reconstitute from the user's active (unexpired, unconsumed) tokens of {@code type}. */
    public static UserTokens reconstitute(UUID userId, TokenType type, List<Token> activeTokens) {
        return new UserTokens(userId, type, activeTokens);
    }

    UUID userId() {
        return userId;
    }

    TokenType type() {
        return type;
    }

    /** When a (still-active) token was most recently issued, if any. */
    Optional<Instant> lastIssuedAt() {
        return activeTokens.stream().map(Token::createdAt).max(Instant::compareTo);
    }

    /** A live token, if the user has one. */
    Optional<Token> activeToken() {
        return activeTokens.stream().findFirst();
    }

    /** Number of live tokens the user currently holds. */
    public int activeCount() {
        return activeTokens.size();
    }

    /** Whether the last issuance was less than {@code cooldown} ago. */
    boolean withinCooldown(Instant now, Duration cooldown) {
        return lastIssuedAt().map(last -> last.isAfter(now.minus(cooldown))).orElse(false);
    }

    /** Whether the user already holds {@code max} or more live tokens. */
    boolean reachedLimit(int max) {
        return activeTokens.size() >= max;
    }

    /** Whether a new token may be issued now — not within the cooldown and under the live-token cap. */
    boolean canIssue(Instant now, Duration cooldown, int max) {
        return !withinCooldown(now, cooldown) && !reachedLimit(max);
    }

    /**
     * Issue a fresh verification / reset token under the holder's policy (the {@link TokenType}'s TTL,
     * a 60s cooldown, at most {@value #MAX_ACTIVE} live tokens): mint and hold a new token and return it
     * (raw value + expiry) for delivery. Empty when throttled — within the cooldown or at the live-token cap.
     */
    public Optional<Token.Issued> issue(Instant now) {
        return issue(now, type.ttl(), COOLDOWN, MAX_ACTIVE);
    }

    /**
     * Issue a fresh token if the policy allows: mint and hold a new token, and return it (raw value +
     * expiry) for delivery. Empty when throttled (within the cooldown or at the live-token cap).
     */
    Optional<Token.Issued> issue(Instant now, Duration ttl, Duration cooldown, int max) {
        if (!canIssue(now, cooldown, max)) {
            return Optional.empty();
        }
        Token.Issued issued = Token.issue(userId, type, ttl, now);
        activeTokens.add(issued.token());
        return Optional.of(issued);
    }

    /**
     * Void every live token the holder carries — used once the tokens' purpose is fulfilled (e.g. the
     * email address was verified) so leftover resend links stop working. Returns how many were voided.
     */
    public int revokeAll(Instant now) {
        int revoked = 0;
        for (Token token : activeTokens) {
            if (token.revoke(now)) {
                revoked++;
            }
        }
        return revoked;
    }

    /** The held tokens (including any just issued) — for the repository to persist. */
    public List<Token> members() {
        return Collections.unmodifiableList(activeTokens);
    }
}