package com.example.demo.iam.internal.domain.token;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.time.Duration;
import java.time.Instant;
import java.util.Base64;
import java.util.HexFormat;
import java.util.UUID;
import lombok.AccessLevel;
import lombok.NoArgsConstructor;
import org.springframework.data.domain.AbstractAggregateRoot;

/**
 * Aggregate root for a single-use, time-limited token issued to a {@code User} — email verification or
 * password reset (see {@link TokenType}).
 *
 * <p>Only the SHA-256 <em>hash</em> of the secret is persisted; the raw value is returned once from
 * {@link #issue} (for the caller to deliver) and never stored, so a database leak exposes no usable
 * links. Verification ({@link #consume}) re-hashes the presented value and compares in constant time.
 */
@Entity
@Table(name = "tokens")
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class Token extends AbstractAggregateRoot<Token> {

    /** Bytes of entropy in the raw token (256-bit). */
    private static final int RAW_TOKEN_BYTES = 32;

    private static final SecureRandom RANDOM = new SecureRandom();

    @Id
    private UUID id;

    /** The user this token authenticates (ID reference into the user aggregate). */
    private UUID userId;

    @Enumerated(EnumType.STRING)
    private TokenType type;

    /** SHA-256 hex of the raw token — the raw value itself is never persisted. */
    @Column(name = "token_hash", nullable = false, unique = true)
    private String tokenHash;

    private Instant createdAt;

    private Instant expiresAt;

    /** When the token was used; null while still unused. */
    private Instant consumedAt;

    /**
     * Issue a fresh token: generates the secret, stores only its hash, and returns both the aggregate
     * (to persist) and the raw value (to deliver — it is available nowhere else afterwards).
     */
    public static Issued issue(UUID userId, TokenType type, Duration ttl, Instant now) {
        String raw = generateRawToken();
        Token token = new Token();
        token.id = UUID.randomUUID();
        token.userId = userId;
        token.type = type;
        token.tokenHash = sha256(raw);
        token.createdAt = now;
        token.expiresAt = token.createdAt.plus(ttl);
        return new Issued(token, raw);
    }

    /**
     * Consume this token if {@code rawToken} matches and it is neither expired nor already used.
     *
     * @return {@code true} if it was valid and is now marked consumed; {@code false} otherwise (no change)
     */
    public boolean consume(String rawToken, Instant now) {
        if (consumedAt != null || now.isAfter(expiresAt)) {
            return false;
        }
        if (!MessageDigest.isEqual(tokenHash.getBytes(StandardCharsets.UTF_8),
                sha256(rawToken).getBytes(StandardCharsets.UTF_8))) {
            return false;
        }
        this.consumedAt = now;
        return true;
    }

    /**
     * Whether this token could still be consumed at {@code now} — a read that changes nothing, for
     * pre-validating a link before the user fills a form against it. Matching the presented secret is
     * the repository lookup's job ({@code findByRawToken} finds by hash); a token that was found IS the
     * one the raw value names, so all that is left to ask is whether it is spent or lapsed.
     */
    public boolean usableAt(Instant now) {
        return consumedAt == null && !now.isAfter(expiresAt);
    }

    /**
     * Void this token without presenting its secret — administrative invalidation, e.g. sibling
     * verification links being closed once the address is confirmed. No-op when already consumed.
     *
     * @return {@code true} if the token was live and is now voided
     */
    public boolean revoke(Instant now) {
        if (consumedAt != null) {
            return false;
        }
        this.consumedAt = now;
        return true;
    }

    public UUID userId() {
        return userId;
    }

     TokenType type() {
        return type;
    }

     Instant createdAt() {
        return createdAt;
    }

     Instant expiresAt() {
        return expiresAt;
    }

     boolean isConsumed() {
        return consumedAt != null;
    }

    /** SHA-256 hex of a raw token — lets the application look a token up by its stored hash. */
    public static String hash(String rawToken) {
        return sha256(rawToken);
    }

    private static String generateRawToken() {
        byte[] bytes = new byte[RAW_TOKEN_BYTES];
        RANDOM.nextBytes(bytes);
        return Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
    }

    private static String sha256(String value) {
        try {
            byte[] digest = MessageDigest.getInstance("SHA-256").digest(value.getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(digest);
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("SHA-256 not available", e);
        }
    }

    /**
     * A freshly issued token plus its raw secret. The {@code rawValue} exists only here — deliver it
     * (e.g. publish it in an event for the notification module) and discard; only {@code token} is saved.
     */
    public record Issued(Token token, String rawValue) {

        /** When the issued token expires — needed to build the verification link / notification. */
        public Instant expiresAt() {
            return token.expiresAt();
        }
    }
}