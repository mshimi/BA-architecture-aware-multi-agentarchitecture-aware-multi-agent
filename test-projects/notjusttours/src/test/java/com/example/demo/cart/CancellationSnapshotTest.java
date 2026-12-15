package com.example.demo.cart;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;

/**
 * The frozen cancellation policy's refund math: {@link CancellationSnapshot#refundPercentFor} picks the most
 * generous tier still met by the hours remaining, and refunds nothing when none is met.
 */
class CancellationSnapshotTest {

    private static CancellationSnapshot tiered() {
        return new CancellationSnapshot(UUID.randomUUID(), "Standard", List.of(
                new CancellationSnapshot.Tier(48, 100),
                new CancellationSnapshot.Tier(24, 50),
                new CancellationSnapshot.Tier(0, 0)));
    }

    @Test
    void picksTheMostGenerousTierStillMet() {
        CancellationSnapshot policy = tiered();
        assertThat(policy.refundPercentFor(72)).isEqualTo(100);
        assertThat(policy.refundPercentFor(48)).isEqualTo(100);
        assertThat(policy.refundPercentFor(30)).isEqualTo(50);
        assertThat(policy.refundPercentFor(24)).isEqualTo(50);
        assertThat(policy.refundPercentFor(5)).isEqualTo(0);
    }

    @Test
    void refundsNothingWhenNoTierExists() {
        CancellationSnapshot none = new CancellationSnapshot(UUID.randomUUID(), "None", List.of());
        assertThat(none.refundPercentFor(1000)).isZero();
    }

    @Test
    void refundsNothingWhenCancelledBelowTheOnlyThreshold() {
        CancellationSnapshot strict = new CancellationSnapshot(UUID.randomUUID(), "Strict",
                List.of(new CancellationSnapshot.Tier(24, 100)));
        assertThat(strict.refundPercentFor(2)).isZero();
        assertThat(strict.refundPercentFor(30)).isEqualTo(100);
    }
}
