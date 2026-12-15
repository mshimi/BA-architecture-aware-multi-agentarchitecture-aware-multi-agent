package com.example.demo.catalog.internal.domain.excursion;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatExceptionOfType;

import com.example.demo.catalog.internal.domain.excursion.transfer.TransferRequirement;
import com.example.demo.catalog.internal.domain.excursion.cancellation.CancellationPolicy;
import com.example.demo.catalog.internal.domain.excursion.cancellation.CancellationTier;
import com.example.demo.catalog.internal.domain.excursion.children.ChildAgeBand;
import com.example.demo.catalog.internal.domain.excursion.children.ChildrenPolicy;
import com.example.demo.catalog.internal.domain.excursion.children.ChildrenPolicyUsage;
import com.example.demo.language.Language;
import com.example.demo.shared.domain.i18n.Translated;
import com.example.demo.shared.domain.money.Currency;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.Test;

/**
 * Unit tests for the catalog excursion domain layer — mirrors the Go {@code constraints_test.go} /
 * {@code excursion_test.go}: the constraint / policy value-object invariants, and the aggregate's
 * constraint, policy, type and publication mutations. No Spring / DB.
 */
class ExcursionDomainTest {

    private static Excursion newExcursion() {
        return Excursion.builder(
                        new Translated<>(Map.of(Language.ENGLISH, "Sunset Felucca Cruise")),
                        ExcursionType.SHARED,
                        TransferRequirement.OPTIONAL,
                        SupplierInfo.of(UUID.randomUUID()),
                        Currency.EUR)
                .build();
    }

    // ── Constraint VOs ────────────────────────────────────────────────────────────────────────────

    @Test
    void paxRangeValidatesAndCovers() {
        assertThatExceptionOfType(ExcursionException.InvalidPaxRange.class)
                .isThrownBy(() -> new PaxRange(0, null));
        assertThatExceptionOfType(ExcursionException.InvalidPaxRange.class)
                .isThrownBy(() -> new PaxRange(4, 2));

        PaxRange range = new PaxRange(2, 6);
        assertThat(range.covers(1)).isFalse();
        assertThat(range.covers(2)).isTrue();
        assertThat(range.covers(6)).isTrue();
        assertThat(range.covers(7)).isFalse();
        assertThat(PaxRange.defaultRange().openEnded()).isTrue();
        assertThat(PaxRange.defaultRange().covers(999)).isTrue();
    }

    @Test
    void durationMustBePositive() {
        assertThatExceptionOfType(ExcursionException.InvalidDuration.class).isThrownBy(() -> new Duration(0));
        assertThat(new Duration(90).minutes()).isEqualTo(90);
    }

    @Test
    void childAdmissionRequiresMinAgeWhenBarred() {
        assertThatExceptionOfType(ExcursionException.InvalidChildAdmission.class)
                .isThrownBy(() -> new ChildAdmission(false, null));
        assertThatExceptionOfType(ExcursionException.InvalidChildAdmission.class)
                .isThrownBy(() -> new ChildAdmission(true, -1));
        assertThat(ChildAdmission.defaultAdmission().childrenAllowed()).isTrue();
        assertThat(new ChildAdmission(false, 16).minAge()).isEqualTo(16);
    }

    // ── Cancellation policy ─────────────────────────────────────────────────────────────────────────

    @Test
    void cancellationPolicyOrdersTiersAndComputesRefund() {
        CancellationPolicy policy = CancellationPolicy.create("Standard", "notes", List.of(
                new CancellationTier(24, 50, 0),
                new CancellationTier(48, 100, 0)));

        assertThat(policy.tiers()).extracting(CancellationTier::hoursBeforeDeparture).containsExactly(48, 24);
        assertThat(policy.refundPercentFor(50)).isEqualTo(100);
        assertThat(policy.refundPercentFor(30)).isEqualTo(50);
        assertThat(policy.refundPercentFor(10)).isZero();
    }

    @Test
    void cancellationPolicyRejectsBadInput() {
        assertThatExceptionOfType(ExcursionException.InvalidCancellationPolicy.class)
                .isThrownBy(() -> CancellationPolicy.create(" ", "", List.of(new CancellationTier(24, 50, 0))));
        assertThatExceptionOfType(ExcursionException.InvalidCancellationPolicy.class)
                .isThrownBy(() -> CancellationPolicy.create("P", "", List.of()));
        // duplicate thresholds
        assertThatExceptionOfType(ExcursionException.InvalidCancellationPolicy.class)
                .isThrownBy(() -> CancellationPolicy.create("P", "", List.of(
                        new CancellationTier(24, 50, 0), new CancellationTier(24, 30, 0))));
        // non-monotonic: nearer to departure grants MORE
        assertThatExceptionOfType(ExcursionException.InvalidCancellationPolicy.class)
                .isThrownBy(() -> CancellationPolicy.create("P", "", List.of(
                        new CancellationTier(48, 50, 0), new CancellationTier(24, 100, 0))));
    }

    // ── Children policy ─────────────────────────────────────────────────────────────────────────────

    @Test
    void childrenPolicyOrdersBandsAndFindsByAge() {
        ChildrenPolicy policy = ChildrenPolicy.create("Kids", ChildrenPolicyUsage.EXCURSION, List.of(
                new ChildAgeBand("teen", 12, 17, 80, 0),
                new ChildAgeBand("child", 2, 11, 50, 0)));

        assertThat(policy.bands()).extracting(ChildAgeBand::ageFrom).containsExactly(2, 12);
        assertThat(policy.bandFor(5)).get().extracting(ChildAgeBand::percentage).isEqualTo(50);
        assertThat(policy.bandFor(15)).get().extracting(ChildAgeBand::percentage).isEqualTo(80);
        assertThat(policy.bandFor(30)).isEmpty();
        assertThat(policy.coversExcursion()).isTrue();
        assertThat(policy.coversTransfer()).isFalse();
    }

    @Test
    void childrenPolicyRejectsOverlapAndEmpty() {
        assertThatExceptionOfType(ExcursionException.InvalidChildrenPolicy.class)
                .isThrownBy(() -> ChildrenPolicy.create("K", ChildrenPolicyUsage.BOTH, List.of()));
        assertThatExceptionOfType(ExcursionException.InvalidChildrenPolicy.class)
                .isThrownBy(() -> ChildrenPolicy.create("K", ChildrenPolicyUsage.BOTH, List.of(
                        new ChildAgeBand("a", 2, 10, 50, 0), new ChildAgeBand("b", 8, 15, 80, 0))));
    }

    // ── Aggregate: construction defaults + constraint/type/publication mutations ─────────────────────

    @Test
    void childrenPolicyAddRemoveAndUsageConflict() {
        Excursion excursion = newExcursion();
        ChildrenPolicy excursionPolicy = ChildrenPolicy.create("Excursion kids", ChildrenPolicyUsage.EXCURSION,
                List.of(new ChildAgeBand("child", 2, 11, 50, 0)));
        ChildrenPolicy bothPolicy = ChildrenPolicy.create("Both", ChildrenPolicyUsage.BOTH,
                List.of(new ChildAgeBand("child", 2, 11, 50, 0)));
        ChildrenPolicy transferPolicy = ChildrenPolicy.create("Transfer kids", ChildrenPolicyUsage.TRANSFER,
                List.of(new ChildAgeBand("child", 2, 11, 50, 0)));

        excursion.addChildrenPolicy(excursionPolicy);
        // BOTH overlaps the EXCURSION role already covered → conflict.
        assertThatExceptionOfType(ExcursionException.ChildrenPolicyUsageConflict.class)
                .isThrownBy(() -> excursion.addChildrenPolicy(bothPolicy));
        // TRANSFER is a free role → allowed.
        excursion.addChildrenPolicy(transferPolicy);

        excursion.removeChildrenPolicy(excursionPolicy.id());
        assertThatExceptionOfType(ExcursionException.ChildrenPolicyNotFound.class)
                .isThrownBy(() -> excursion.removeChildrenPolicy(UUID.randomUUID()));
    }
}
