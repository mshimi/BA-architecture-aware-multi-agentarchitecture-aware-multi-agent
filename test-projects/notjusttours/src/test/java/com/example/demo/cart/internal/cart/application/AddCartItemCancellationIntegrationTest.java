package com.example.demo.cart.internal.cart.application;

import static org.assertj.core.api.Assertions.assertThat;

import com.example.demo.cart.CancellationSnapshot;
import com.example.demo.cart.internal.cart.domain.ExcursionCartItem;
import com.example.demo.catalog.internal.domain.excursion.ExcursionType;
import com.example.demo.catalog.internal.domain.excursion.transfer.TransferRequirement;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.transaction.annotation.Transactional;

/**
 * Group E of {@code docs/cart-pricing-test-scenarios.md} — the cancellation policy is frozen onto the item as a
 * {@link CancellationSnapshot}. An explicit policy is copied verbatim; when none is set the excursion builder
 * supplies a default, so every item carries one (the adapter's "no policy ⇒ not bookable" guard is defensive and
 * not reachable through normal seeding).
 */
class AddCartItemCancellationIntegrationTest extends CartPricingFixtures {

    @Test
    @Transactional
    void theCancellationPolicyIsFrozenOntoTheItemInTierOrder() {
        UUID id = seedExcursion("E Standard Policy", ExcursionType.SHARED, TransferRequirement.OPTIONAL, null);
        openDailySchedule(id);
        adultRule(id, "50.00");
        attachCancellation(id); // 48h→100%, 24h→50%, 0h→0%

        ExcursionCartItem item = addAndLoadItem(command(slug("E Standard Policy"), null, 2, List.of()));

        CancellationSnapshot snap = item.getCommercials().cancellationSnapshot();
        assertThat(snap).isNotNull();
        assertThat(snap.id()).isNotNull();
        assertThat(snap.name()).isEqualTo("Standard");
        assertThat(item.getCommercials().cancellationId()).isEqualTo(snap.id());
        assertThat(snap.tiers()).containsExactly(
                new CancellationSnapshot.Tier(48, 100),
                new CancellationSnapshot.Tier(24, 50),
                new CancellationSnapshot.Tier(0, 0));
    }

    @Test
    @Transactional
    void aDefaultCancellationPolicyIsAppliedWhenNoneIsSetExplicitly() {
        UUID id = seedExcursion("E Default Policy", ExcursionType.SHARED, TransferRequirement.OPTIONAL, null);
        openDailySchedule(id);
        adultRule(id, "50.00");
        // no attachCancellation(id) — the excursion builder supplies its default policy

        ExcursionCartItem item = addAndLoadItem(command(slug("E Default Policy"), null, 2, List.of()));

        CancellationSnapshot snap = item.getCommercials().cancellationSnapshot();
        assertThat(snap).isNotNull();
        assertThat(snap.id()).isNotNull();
        assertThat(snap.tiers()).isNotEmpty();
    }
}
