package com.example.demo.cart.internal.cart.application;

import static org.assertj.core.api.Assertions.assertThat;

import com.example.demo.cart.internal.shared.AreaTransferSnapshot;
import com.example.demo.cart.ExcursionBreakdown;
import com.example.demo.cart.internal.cart.domain.ExcursionCartItem;
import com.example.demo.cart.PickupSnapshot;
import com.example.demo.catalog.internal.domain.excursion.ExcursionType;
import com.example.demo.catalog.internal.domain.excursion.children.ChildAgeBand;
import com.example.demo.catalog.internal.domain.excursion.children.ChildrenPolicy;
import com.example.demo.catalog.internal.domain.excursion.children.ChildrenPolicyUsage;
import com.example.demo.catalog.internal.domain.excursion.transfer.TransferRequirement;
import com.example.demo.language.Language;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.transaction.annotation.Transactional;

/**
 * Group D of {@code docs/cart-pricing-test-scenarios.md} — the geography → transfer path: resolving the chosen hotel
 * to its area, pricing the transfer (marked up, its own child bands, never discounted) into the breakdown, and
 * freezing the {@link AreaTransferSnapshot}. Failure rows (required-without-pickup, uncovered area, unavailable
 * transfer) live in {@code AddCartItemFailureIntegrationTest}.
 */
class AddCartItemTransferIntegrationTest extends CartPricingFixtures {

    private static ChildrenPolicy transferBand0to5at50() {
        return ChildrenPolicy.create("Transfer kids", ChildrenPolicyUsage.TRANSFER,
                List.of(new ChildAgeBand("Young child", 0, 5, 50, 0)));
    }

    @Test
    @Transactional
    void optionalTransferWithACoveredPickupIsPricedAndSnapshotted() {
        UUID id = seedExcursion("D Optional Covered", ExcursionType.SHARED, TransferRequirement.OPTIONAL, null);
        openDailySchedule(id);
        adultRule(id, "50.00");
        attachCancellation(id);
        Pickup pickup = seedAreaWithHotel("D1");
        assignArea(id, pickup.areaId(), "10.00");

        ExcursionCartItem item = addAndLoadItem(command(slug("D Optional Covered"), pickup.hotelId(), 2, List.of()));
        ExcursionBreakdown bd = (ExcursionBreakdown) item.getBreakdown();

        // Transfer priced into the breakdown: 2 × 10 NET = 20, marked up 50 % → 30 sales; excursion unchanged.
        assertLine(bd.transfer(), "20.00", "10.00", "30.00");
        assertThat(bd.excursionFinal()).isEqualTo(eur("150.00"));
        assertThat(bd.grandTotal()).isEqualTo(eur("180.00")); // 150 + 30

        // The frozen area-transfer snapshot carries the area id, the pickup window and the NET per-person / total.
        AreaTransferSnapshot snap = item.getCommercials().areaTransferSnapshot();
        assertThat(snap).isNotNull();
        assertThat(snap.id()).isEqualTo(pickup.areaId());
        assertThat(snap.pickupEarliestMinutes()).isEqualTo(30);
        assertThat(snap.pickupLatestMinutes()).isEqualTo(45);
        assertThat(snap.perPerson()).isEqualTo(eur("10.00"));
        assertThat(snap.total()).isEqualTo(eur("20.00"));
        assertThat(item.getCommercials().areaTransferId()).isEqualTo(pickup.areaId());

        // The chosen pickup place (hotel) is frozen on the item as both the id and a snapshot.
        assertThat(item.getPickupPlaceId()).isEqualTo(pickup.hotelId());
        PickupSnapshot place = item.getPickupSnapshot();
        assertThat(place).isNotNull();
        assertThat(place.id()).isEqualTo(pickup.hotelId());
        assertThat(place.areaId()).isEqualTo(pickup.areaId());
        assertThat(place.name().get(Language.ENGLISH)).isEqualTo("D1 hotel");
    }

    @Test
    @Transactional
    void noPickupMeansNoTransferAndNoSnapshot() {
        UUID id = seedExcursion("D No Pickup", ExcursionType.SHARED, TransferRequirement.OPTIONAL, null);
        openDailySchedule(id);
        adultRule(id, "50.00");
        attachCancellation(id);

        ExcursionCartItem item = addAndLoadItem(command(slug("D No Pickup"), null, 2, List.of()));
        ExcursionBreakdown bd = (ExcursionBreakdown) item.getBreakdown();

        assertThat(bd.transfer()).isNull();
        assertThat(bd.grandTotal()).isEqualTo(eur("150.00"));
        assertThat(item.getCommercials().areaTransferSnapshot()).isNull();
        assertThat(item.getCommercials().areaTransferId()).isNull();
        assertThat(item.getPickupPlaceId()).isNull();
        assertThat(item.getPickupSnapshot()).isNull();
    }

    @Test
    @Transactional
    void requiredTransferWithACoveredPickupIsPriced() {
        UUID id = seedExcursion("D Required Covered", ExcursionType.SHARED, TransferRequirement.REQUIRED, null);
        openDailySchedule(id);
        adultRule(id, "50.00");
        attachCancellation(id);
        Pickup pickup = seedAreaWithHotel("D3");
        assignArea(id, pickup.areaId(), "10.00");

        ExcursionBreakdown bd = addAndLoad(command(slug("D Required Covered"), pickup.hotelId(), 2, List.of()));

        assertLine(bd.transfer(), "20.00", "10.00", "30.00");
        assertThat(bd.grandTotal()).isEqualTo(eur("180.00"));
    }

    @Test
    @Transactional
    void transferChildUsesTheTransferBandNotTheExcursionPrice() {
        // Only a TRANSFER-usage policy: the child pays the full adult NET for the excursion but half for the transfer.
        UUID id = seedExcursion("D Transfer Child", ExcursionType.SHARED, TransferRequirement.OPTIONAL,
                transferBand0to5at50());
        openDailySchedule(id);
        adultRule(id, "50.00");
        attachCancellation(id);
        Pickup pickup = seedAreaWithHotel("D8");
        assignArea(id, pickup.areaId(), "10.00");

        // 1 adult + a 4-year-old in the covered area.
        ExcursionBreakdown bd = addAndLoad(command(slug("D Transfer Child"), pickup.hotelId(), 1, List.of(4)));

        // Excursion: adult 50 + child at full adult NET 50 = 100 → 150 sales (no excursion child policy).
        assertLine(bd.excursion(), "100.00", "50.00", "150.00");
        // Transfer: adult 10 + child at the 50 % transfer band 5 = 15 NET → 22.50 sales.
        assertLine(bd.transfer(), "15.00", "7.50", "22.50");
        assertThat(bd.grandTotal()).isEqualTo(eur("172.50")); // 150 + 22.50
    }

    @Test
    @Transactional
    void includedTransferAtZeroCostIsStillSnapshotted() {
        UUID id = seedExcursion("D Zero Transfer", ExcursionType.SHARED, TransferRequirement.OPTIONAL, null);
        openDailySchedule(id);
        adultRule(id, "50.00");
        attachCancellation(id);
        Pickup pickup = seedAreaWithHotel("D9");
        assignArea(id, pickup.areaId(), "0.00"); // transfer included at no charge

        ExcursionCartItem item = addAndLoadItem(command(slug("D Zero Transfer"), pickup.hotelId(), 2, List.of()));
        ExcursionBreakdown bd = (ExcursionBreakdown) item.getBreakdown();

        assertLine(bd.transfer(), "0.00", "0.00", "0.00");
        assertThat(bd.grandTotal()).isEqualTo(eur("150.00")); // excursion only
        AreaTransferSnapshot snap = item.getCommercials().areaTransferSnapshot();
        assertThat(snap).isNotNull();
        assertThat(snap.perPerson()).isEqualTo(eur("0.00"));
        assertThat(snap.total()).isEqualTo(eur("0.00"));
    }
}
