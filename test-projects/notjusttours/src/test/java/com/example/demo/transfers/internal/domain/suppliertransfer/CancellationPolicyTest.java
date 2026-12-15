package com.example.demo.transfers.internal.domain.suppliertransfer;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.example.demo.transfers.TransfersException;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;

/**
 * The refund schedule — a customer-facing money promise. Every percent returned by
 * {@link CancellationPolicy#refundPercentFor} is multiplied against real payments, so the boundaries (exactly at
 * a tier's threshold, just under it, below every tier) must be pinned exactly.
 *
 * <p>The invariants live in the canonical constructor on purpose: the policy is persisted as a JSON document on
 * {@code SupplierTransferConfig}, so a reload goes through the same constructor as {@code create(...)} — a
 * corrupted or hand-edited document must be rejected the same way bad API input is. The constructor tests below
 * therefore double as the JSON-reload validation tests.
 */
class CancellationPolicyTest {

    private static CancellationTier tier(int hours, int refund) {
        // sortOrder is reassigned by create(); any value works for direct construction as long as ordering holds
        return new CancellationTier(hours, refund, 0);
    }

    // ── refundPercentFor: the money boundaries ──────────────────────────────────────

    @Test
    void cancellingExactlyAtATiersThresholdEarnsThatTiersRefund() {
        // "at least 48h before" must include 48h itself — a customer cancelling on the boundary was promised
        // the full refund; rounding them down to the next tier silently keeps half their money.
        CancellationPolicy policy = CancellationPolicy.defaults();

        assertThat(policy.refundPercentFor(48)).isEqualTo(100);
        assertThat(policy.refundPercentFor(24)).isEqualTo(50);
    }

    @Test
    void cancellingOneHourInsideAThresholdDropsToTheNextTier() {
        CancellationPolicy policy = CancellationPolicy.defaults();

        assertThat(policy.refundPercentFor(47)).isEqualTo(50);
        assertThat(policy.refundPercentFor(23)).isZero();
    }

    @Test
    void cancellingBelowEveryTierRefundsNothing() {
        CancellationPolicy policy = CancellationPolicy.defaults();

        assertThat(policy.refundPercentFor(0)).isZero();
    }

    @Test
    void cancellingFarInAdvanceEarnsTheMostGenerousTier() {
        CancellationPolicy policy = CancellationPolicy.defaults();

        assertThat(policy.refundPercentFor(1000)).isEqualTo(100);
    }

    @Test
    void aZeroHourTierMakesEveryCancellationRefundable() {
        // A "free cancellation any time" schedule: the 0h tier catches everything down to departure.
        CancellationPolicy policy = CancellationPolicy.create("Flexible", null, List.of(tier(0, 100)));

        assertThat(policy.refundPercentFor(0)).isEqualTo(100);
    }

    // ── create: canonicalization ────────────────────────────────────────────────────

    @Test
    void createReordersTiersByHoursDescendingAndReassignsSortOrder() {
        // Callers (and the admin API) may send tiers in any order; the canonical hours-descending order is what
        // refundPercentFor's first-match scan relies on — a mis-ordered list would match the wrong tier.
        CancellationPolicy policy = CancellationPolicy.create("Standard", null,
                List.of(tier(24, 50), tier(72, 100), tier(48, 75)));

        assertThat(policy.tiers()).containsExactly(
                new CancellationTier(72, 100, 0),
                new CancellationTier(48, 75, 1),
                new CancellationTier(24, 50, 2));
        assertThat(policy.refundPercentFor(50)).isEqualTo(75);
    }

    @Test
    void everyCreateMintsAFreshIdentity() {
        // Editing is replace-not-mutate: two creations of the same schedule are two policies.
        CancellationPolicy first = CancellationPolicy.create("Standard", null, List.of(tier(48, 100)));
        CancellationPolicy second = CancellationPolicy.create("Standard", null, List.of(tier(48, 100)));

        assertThat(first.id()).isNotEqualTo(second.id());
    }

    @Test
    void nameAndNotesAreStrippedAndNullNotesBecomeEmpty() {
        CancellationPolicy policy = CancellationPolicy.create("  Standard  ", null, List.of(tier(48, 100)));

        assertThat(policy.name()).isEqualTo("Standard");
        assertThat(policy.notes()).isEmpty();
    }

    // ── Constructor invariants (also the JSON-reload guard) ────────────────────────

    @Test
    void aBlankNameIsRejected() {
        assertThatThrownBy(() -> new CancellationPolicy(UUID.randomUUID(), "   ", null, List.of(tier(48, 100))))
                .isInstanceOf(TransfersException.InvalidCancellationPolicy.class);
    }

    @Test
    void atLeastOneTierIsRequired() {
        assertThatThrownBy(() -> CancellationPolicy.create("Standard", null, List.of()))
                .isInstanceOf(TransfersException.InvalidCancellationPolicy.class);
        assertThatThrownBy(() -> new CancellationPolicy(UUID.randomUUID(), "Standard", null, null))
                .isInstanceOf(TransfersException.InvalidCancellationPolicy.class);
    }

    @Test
    void tiersOutOfDescendingOrderAreRejectedOnReload() {
        // create() would have sorted these; only a tampered/corrupted JSON document can arrive mis-ordered,
        // and it must not load — refundPercentFor's first-match scan assumes the canonical order.
        assertThatThrownBy(() -> new CancellationPolicy(UUID.randomUUID(), "Standard", null,
                List.of(tier(24, 50), tier(48, 100))))
                .isInstanceOf(TransfersException.InvalidCancellationPolicy.class);
    }

    @Test
    void duplicateThresholdsAreRejected() {
        // Two tiers at the same hour would make the refund ambiguous (whichever scans first wins).
        assertThatThrownBy(() -> new CancellationPolicy(UUID.randomUUID(), "Standard", null,
                List.of(tier(48, 100), tier(48, 50))))
                .isInstanceOf(TransfersException.InvalidCancellationPolicy.class);
    }

    @Test
    void aRefundThatGrowsAsTheTripNearsIsRejected() {
        // Monotonicity is the schedule's economic sanity check: cancelling later must never pay back more,
        // otherwise customers are incentivised to wait and the supplier's exposure grows toward departure.
        assertThatThrownBy(() -> CancellationPolicy.create("Standard", null,
                List.of(tier(48, 50), tier(24, 80))))
                .isInstanceOf(TransfersException.InvalidCancellationPolicy.class);
    }

    @Test
    void equalRefundsAcrossConsecutiveTiersAreAllowed() {
        // "never increases" permits flat stretches — a plateau is a valid commercial schedule.
        CancellationPolicy policy = CancellationPolicy.create("Flat", null,
                List.of(tier(48, 50), tier(24, 50)));

        assertThat(policy.refundPercentFor(30)).isEqualTo(50);
    }

    // ── CancellationTier invariants ─────────────────────────────────────────────────

    @Test
    void aTierRejectsNegativeHoursAndOutOfRangePercents() {
        assertThatThrownBy(() -> new CancellationTier(-1, 50, 0))
                .isInstanceOf(TransfersException.InvalidCancellationPolicy.class);
        assertThatThrownBy(() -> new CancellationTier(24, -1, 0))
                .isInstanceOf(TransfersException.InvalidCancellationPolicy.class);
        assertThatThrownBy(() -> new CancellationTier(24, 101, 0))
                .isInstanceOf(TransfersException.InvalidCancellationPolicy.class);
    }

    @Test
    void theRefundRangeBoundsThemselvesAreValid() {
        // 0% (no refund) and 100% (full refund) are both legitimate promises.
        assertThat(new CancellationTier(24, 0, 0).refundPercent()).isZero();
        assertThat(new CancellationTier(24, 100, 0).refundPercent()).isEqualTo(100);
    }

    @Test
    void theDefaultScheduleIsTheDocumentedOne() {
        // 100% ≥48h, 50% ≥24h, else 0% — this is what every transfer created without an explicit policy
        // promises customers, so a drift here silently changes live refund maths platform-wide.
        CancellationPolicy defaults = CancellationPolicy.defaults();

        assertThat(defaults.name()).isEqualTo("Standard");
        assertThat(defaults.tiers()).containsExactly(
                new CancellationTier(48, 100, 0),
                new CancellationTier(24, 50, 1));
    }
}
