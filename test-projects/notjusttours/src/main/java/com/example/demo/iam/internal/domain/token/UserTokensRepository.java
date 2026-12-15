package com.example.demo.iam.internal.domain.token;

import java.time.Instant;
import java.util.UUID;

/**
 * Domain repository (port) for the non-persistent {@link UserTokens} holder — loads a user's <em>active</em>
 * tokens of a type as the holder and saves its members back. Framework-agnostic; an adapter under
 * {@code internal/infrastructure} implements it over Spring Data JPA.
 */
public interface UserTokensRepository {

    /** Reconstitute the holder from the user's active (unexpired as of {@code now}, unconsumed) tokens. */
    UserTokens load(UUID userId, TokenType type, Instant now);

    /** Persist the holder's member tokens (the freshly issued one). */
    void save(UserTokens userTokens);
}