package com.example.demo.iam.internal.domain.token;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.Test;

/**
 * Unit tests for the non-persistent {@link UserTokens} holder — the issuance-policy helpers and the
 * cooldown / live-token-cap decision. Built from real {@link Token}s; time is driven via the {@code now}
 * arguments.
 */
class UserTokensTest {

    private static final Duration TTL = Duration.ofHours(24);
    private static final Duration COOLDOWN = Duration.ofSeconds(60);

    private final UUID userId = UUID.randomUUID();

    @Test
    void lastIssuedAtReflectsTheMostRecentToken() {
        assertThat(holder().lastIssuedAt()).isEmpty();
        Token token = fresh();
        assertThat(holder(token).lastIssuedAt()).contains(token.createdAt());
    }

    @Test
    void activeTokenAndCount() {
        assertThat(holder().activeToken()).isEmpty();
        assertThat(holder().activeCount()).isZero();
        assertThat(holder(fresh()).activeToken()).isPresent();
        assertThat(holder(fresh(), fresh()).activeCount()).isEqualTo(2);
    }

    @Test
    void withinCooldownComparesAgainstTheLastIssuance() {
        Token token = fresh();
        Instant created = token.createdAt();

        assertThat(holder(token).withinCooldown(created.plusSeconds(30), COOLDOWN)).isTrue();
        assertThat(holder(token).withinCooldown(created.plusSeconds(120), COOLDOWN)).isFalse();
        assertThat(holder().withinCooldown(Instant.now(), COOLDOWN)).isFalse(); // no tokens
    }

    @Test
    void reachedLimitCountsLiveTokens() {
        assertThat(holder(fresh(), fresh()).reachedLimit(3)).isFalse();
        assertThat(holder(fresh(), fresh(), fresh()).reachedLimit(3)).isTrue();
    }

    @Test
    void canIssueIsCooldownAndCapCombined() {
        Token token = fresh();
        Instant created = token.createdAt();

        assertThat(holder(token).canIssue(created.plusSeconds(30), COOLDOWN, 3)).isFalse();  // within cooldown
        assertThat(holder(token).canIssue(created.plusSeconds(120), COOLDOWN, 3)).isTrue();  // past cooldown, under cap
        assertThat(holder(fresh(), fresh(), fresh())
                .canIssue(created.plusSeconds(120), COOLDOWN, 3)).isFalse();                  // at cap
    }

    @Test
    void issueMintsAndHoldsTheTokenWhenAllowed() {
        UserTokens holder = holder();

        Optional<Token.Issued> issued = holder.issue(Instant.now(), TTL, COOLDOWN, 3);

        assertThat(issued).isPresent();
        assertThat(holder.activeCount()).isEqualTo(1);
        assertThat(holder.members()).hasSize(1);
    }

    @Test
    void issueReturnsEmptyAndChangesNothingWhenThrottled() {
        Token token = fresh();
        UserTokens holder = holder(token);

        Optional<Token.Issued> issued = holder.issue(token.createdAt().plusSeconds(30), TTL, COOLDOWN, 3);

        assertThat(issued).isEmpty();
        assertThat(holder.members()).hasSize(1); // unchanged
    }

    private UserTokens holder(Token... tokens) {
        return UserTokens.reconstitute(userId, TokenType.EMAIL_VERIFICATION, List.of(tokens));
    }

    private Token fresh() {
        return Token.issue(userId, TokenType.EMAIL_VERIFICATION, TTL, java.time.Instant.now()).token();
    }
}