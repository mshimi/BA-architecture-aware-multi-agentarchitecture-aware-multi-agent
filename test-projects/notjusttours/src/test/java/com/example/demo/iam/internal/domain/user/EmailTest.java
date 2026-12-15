package com.example.demo.iam.internal.domain.user;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.UUID;
import org.junit.jupiter.api.Test;

/**
 * Unit tests for the aggregate's {@link Email} value object — it normalises and re-validates through
 * the boundary {@link com.example.demo.shared.inputs.Email}, so a {@code User} can never hold an
 * invalid or non-normalised address.
 */
class EmailTest {

    @Test
    void normalisesByTrimmingAndLowercasing() {
        assertThat(new Email("  Foo.Bar@Example.COM  ").value()).isEqualTo("foo.bar@example.com");
    }

    @Test
    void rejectsBlankValue() {
        assertThatThrownBy(() -> new Email("  ")).isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void rejectsMalformedAddress() {
        assertThatThrownBy(() -> new Email("not-an-email")).isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void buildsFromTheBoundaryInputVo() {
        var input = new com.example.demo.shared.inputs.Email("User@Example.com");
        assertThat(Email.of(input).value()).isEqualTo("user@example.com");
    }

    @Test
    void valueEqualityFollowsTheNormalisedValue() {
        assertThat(new Email("a@b.com")).isEqualTo(new Email("  A@B.COM "));
    }

    @Test
    void tombstonedForPrefixesWithTheUserIdAndKeepsTheOriginal() {
        UUID userId = UUID.fromString("3f2a9c7e-1b44-4e8a-9f01-2c3d5e6f7a8b");

        Email tombstoned = new Email("ada@example.com").tombstonedFor(userId);

        assertThat(tombstoned.value()).isEqualTo("deleted-3f2a9c7e-1b44-4e8a-9f01-2c3d5e6f7a8b-ada@example.com");
    }

    @Test
    void tombstonedForFreesTheOriginalAddress() {
        Email original = new Email("ada@example.com");

        Email tombstoned = original.tombstonedFor(UUID.randomUUID());

        assertThat(tombstoned).isNotEqualTo(original); // re-registering ada@example.com no longer collides
    }

    @Test
    void tombstonedForFallsBackToASyntheticAddressWhenPrefixingWouldOverflow() {
        UUID userId = UUID.randomUUID();
        Email original = new Email("a".repeat(230) + "@example.com"); // prefixed form would exceed 254

        Email tombstoned = original.tombstonedFor(userId);

        assertThat(tombstoned.value()).isEqualTo("deleted-" + userId + "@deleted.invalid");
        assertThat(tombstoned.value().length()).isLessThanOrEqualTo(254);
    }
}