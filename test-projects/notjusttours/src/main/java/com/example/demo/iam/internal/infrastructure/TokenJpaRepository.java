package com.example.demo.iam.internal.infrastructure;

import com.example.demo.iam.internal.domain.token.Token;
import com.example.demo.iam.internal.domain.token.TokenType;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

/**
 * Spring Data JPA repository for {@link Token}. Package-private — used only by the
 * {@code TokenRepositoryAdapter} / {@code UserTokensRepositoryAdapter}; the rest of the module talks to
 * the {@code TokenRepository} / {@code UserTokensRepository} ports.
 */
interface TokenJpaRepository extends JpaRepository<Token, UUID> {

    Optional<Token> findByTokenHash(String tokenHash);

    Optional<Token> findByTokenHashAndType(String tokenHash, TokenType type);

    /** A user's active tokens of a type: unconsumed and not yet expired as of {@code now}. */
    List<Token> findByUserIdAndTypeAndConsumedAtIsNullAndExpiresAtAfter(UUID userId, TokenType type, Instant now);

    /** Purge rows that can never validate again — consumed, or expired before {@code cutoff}. */
    @org.springframework.data.jpa.repository.Modifying
    @org.springframework.data.jpa.repository.Query(
            "delete from Token t where t.consumedAt is not null or t.expiresAt < :cutoff")
    int deleteSpent(Instant cutoff);
}