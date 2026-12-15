package com.example.demo.iam.internal.domain.token;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Duration;
import java.time.Instant;
import java.util.UUID;
import org.junit.jupiter.api.Test;

/**
 * Unit tests for the {@link Token} aggregate — issuance returns a usable raw secret while persisting
 * only its hash, and {@link Token#consume} enforces match / expiry / single-use.
 */
class TokenTest {

    private static final Duration TTL = Duration.ofMinutes(30);

    @Test
    void issueProducesAnUnconsumedTokenWithAMatchingRawValue() {
        UUID userId = UUID.randomUUID();

        Token.Issued issued = Token.issue(userId, TokenType.EMAIL_VERIFICATION, TTL, java.time.Instant.now());
        Token token = issued.token();

        assertThat(token.userId()).isEqualTo(userId);
        assertThat(token.type()).isEqualTo(TokenType.EMAIL_VERIFICATION);
        assertThat(token.isConsumed()).isFalse();
        assertThat(issued.rawValue()).isNotBlank();
        assertThat(token.consume(issued.rawValue(), Instant.now())).isTrue();
    }

    @Test
    void consumeRejectsAWrongRawValue() {
        Token.Issued issued = Token.issue(UUID.randomUUID(), TokenType.EMAIL_VERIFICATION, TTL, java.time.Instant.now());

        assertThat(issued.token().consume("not-the-token", Instant.now())).isFalse();
        assertThat(issued.token().isConsumed()).isFalse();
    }

    @Test
    void consumeRejectsAnExpiredToken() {
        Token.Issued issued = Token.issue(UUID.randomUUID(), TokenType.EMAIL_VERIFICATION, TTL, java.time.Instant.now());
        Instant afterExpiry = issued.token().expiresAt().plusSeconds(1);

        assertThat(issued.token().consume(issued.rawValue(), afterExpiry)).isFalse();
    }

    @Test
    void consumeIsSingleUse() {
        Token.Issued issued = Token.issue(UUID.randomUUID(), TokenType.EMAIL_VERIFICATION, TTL, java.time.Instant.now());

        assertThat(issued.token().consume(issued.rawValue(), Instant.now())).isTrue();
        assertThat(issued.token().consume(issued.rawValue(), Instant.now())).isFalse(); // already used
    }
}