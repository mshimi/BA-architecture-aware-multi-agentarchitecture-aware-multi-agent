package com.example.demo.cart.internal.cart.application;

import static org.assertj.core.api.Assertions.assertThat;

import com.example.demo.cart.ExcursionBreakdown;
import com.example.demo.cart.ExcursionBreakdown.PaxType;
import com.example.demo.catalog.internal.domain.excursion.ExcursionType;
import com.example.demo.catalog.internal.domain.excursion.children.ChildAgeBand;
import com.example.demo.catalog.internal.domain.excursion.children.ChildrenPolicy;
import com.example.demo.catalog.internal.domain.excursion.children.ChildrenPolicyUsage;
import com.example.demo.catalog.internal.domain.excursion.transfer.TransferRequirement;
import com.example.demo.shared.domain.money.Currency;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.transaction.annotation.Transactional;

/**
 * The calculation core of {@code AddCartItemUseCase} — groups A (SHARED per-pax), B (PRIVATE group), C (markup
 * applied), H (currency flows) and I (offers) of {@code docs/cart-pricing-test-scenarios.md}. Every line is priced
 * {@code cost (NET) → markup (default 50 %) → sales}; the excursion offer is subtracted from the gross and the
 * transfer is never discounted.
 */
class AddCartItemPricingIntegrationTest extends CartPricingFixtures {

    private static ChildrenPolicy excursionBand0to5at50() {
        return ChildrenPolicy.create("Kids", ChildrenPolicyUsage.EXCURSION,
                List.of(new ChildAgeBand("Young child", 0, 5, 50, 0)));
    }

    // --- A: SHARED per-person --------------------------------------------------------------------------------------

    @Test
    @Transactional
    void sharedTwoAdultsMarksUpEveryLineAtTheDefaultPercentage() {
        UUID id = seedExcursion("Shared Two Adults", ExcursionType.SHARED, TransferRequirement.OPTIONAL, null);
        openDailySchedule(id);
        adultRule(id, "50.00");
        attachCancellation(id);

        ExcursionBreakdown bd = addAndLoad(command(slug("Shared Two Adults"), null, 2, List.of()));

        assertThat(bd.pax()).hasSize(2);
        assertThat(bd.pax()).allSatisfy(line -> assertThat(line.type()).isEqualTo(PaxType.ADULT));
        assertLine(bd.pax().get(0).price(), "50.00", "25.00", "75.00");
        assertLine(bd.pax().get(1).price(), "50.00", "25.00", "75.00");
        assertLine(bd.excursion(), "100.00", "50.00", "150.00");
        assertThat(bd.offer()).isNull();
        assertThat(bd.transfer()).isNull();
        assertThat(bd.excursionFinal()).isEqualTo(eur("150.00"));
        assertThat(bd.grandTotal()).isEqualTo(eur("150.00"));
        assertThat(bd.currency()).isEqualTo(Currency.EUR); // H: the quote currency flows into the breakdown
    }

    @Test
    @Transactional
    void sharedCoveredChildIsPricedAtItsBandPercentage() {
        UUID id = seedExcursion("Shared Covered Child", ExcursionType.SHARED, TransferRequirement.OPTIONAL,
                excursionBand0to5at50());
        openDailySchedule(id);
        adultRule(id, "50.00");
        attachCancellation(id);

        // 1 adult + a 4-year-old (in the 0–5 band → 50 % of the adult NET = 25.00).
        ExcursionBreakdown bd = addAndLoad(command(slug("Shared Covered Child"), null, 1, List.of(4)));

        assertThat(bd.pax()).hasSize(2);
        assertThat(bd.pax().get(0).type()).isEqualTo(PaxType.ADULT);
        assertLine(bd.pax().get(0).price(), "50.00", "25.00", "75.00");
        ExcursionBreakdown.PaxPrice child = bd.pax().get(1);
        assertThat(child.type()).isEqualTo(PaxType.CHILD);
        assertThat(child.age()).isEqualTo(4);
        assertLine(child.price(), "25.00", "12.50", "37.50");
        assertLine(bd.excursion(), "75.00", "37.50", "112.50");
        assertThat(bd.grandTotal()).isEqualTo(eur("112.50"));
    }

    @Test
    @Transactional
    void sharedUncoveredChildIsPricedAsAnAdult() {
        UUID id = seedExcursion("Shared Uncovered Child", ExcursionType.SHARED, TransferRequirement.OPTIONAL,
                excursionBand0to5at50());
        openDailySchedule(id);
        adultRule(id, "50.00");
        attachCancellation(id);

        // A 10-year-old falls outside the 0–5 band → pays the full adult NET (50.00).
        ExcursionBreakdown bd = addAndLoad(command(slug("Shared Uncovered Child"), null, 1, List.of(10)));

        ExcursionBreakdown.PaxPrice child = bd.pax().get(1);
        assertThat(child.type()).isEqualTo(PaxType.CHILD);
        assertThat(child.age()).isEqualTo(10);
        assertLine(child.price(), "50.00", "25.00", "75.00");
        assertLine(bd.excursion(), "100.00", "50.00", "150.00");
        assertThat(bd.grandTotal()).isEqualTo(eur("150.00"));
    }

    // --- B: PRIVATE group ------------------------------------------------------------------------------------------

    @Test
    @Transactional
    void privateFlatBracketIsASingleGroupLine() {
        UUID id = seedExcursion("Private Flat Group", ExcursionType.PRIVATE, TransferRequirement.OPTIONAL, null);
        openDailySchedule(id);
        groupRule(id, 1, 4, "300.00", "0.00"); // flat 300 for parties of 1–4
        attachCancellation(id);

        ExcursionBreakdown bd = addAndLoad(command(slug("Private Flat Group"), null, 3, List.of()));

        // One GROUP line for the whole party — never split per person.
        assertThat(bd.pax()).hasSize(1);
        ExcursionBreakdown.PaxPrice group = bd.pax().get(0);
        assertThat(group.type()).isEqualTo(PaxType.GROUP);
        assertThat(group.age()).isNull();
        assertLine(group.price(), "300.00", "150.00", "450.00");
        assertLine(bd.excursion(), "300.00", "150.00", "450.00");
        assertThat(bd.grandTotal()).isEqualTo(eur("450.00"));
    }

    @Test
    @Transactional
    void privatePerPersonBracketFoldsChildrenIntoTheHeadCount() {
        UUID id = seedExcursion("Private Per Person", ExcursionType.PRIVATE, TransferRequirement.OPTIONAL, null);
        openDailySchedule(id);
        groupRule(id, 1, 10, "100.00", "20.00"); // base 100 + 20/head
        attachCancellation(id);

        // 2 adults + 1 child = 3 heads → 100 + 20×3 = 160; the child is in the head count, no separate line.
        ExcursionBreakdown bd = addAndLoad(command(slug("Private Per Person"), null, 2, List.of(4)));

        assertThat(bd.pax()).hasSize(1);
        assertThat(bd.pax().get(0).type()).isEqualTo(PaxType.GROUP);
        assertLine(bd.pax().get(0).price(), "160.00", "80.00", "240.00");
        assertThat(bd.grandTotal()).isEqualTo(eur("240.00"));
    }

    // --- I: offers -------------------------------------------------------------------------------------------------

    @Test
    @Transactional
    void offerDiscountsTheExcursionGrossButLeavesTheLinesWhole() {
        UUID id = seedExcursion("Offer Excursion", ExcursionType.SHARED, TransferRequirement.OPTIONAL, null);
        openDailySchedule(id);
        adultRule(id, "50.00");
        attachCancellation(id);
        launchPercentageOffer(id, 10); // 10 % off the excursion NET base (2 × 50 = 100 → saving 10)

        ExcursionBreakdown bd = addAndLoad(command(slug("Offer Excursion"), null, 2, List.of()));

        // The per-pax and excursion lines stay whole (offer is not folded into them)…
        assertLine(bd.excursion(), "100.00", "50.00", "150.00");
        // …the offer is a marked-up saving of its own (10 NET → 15 gross)…
        assertThat(bd.offer()).isNotNull();
        assertLine(bd.offer(), "10.00", "5.00", "15.00");
        // …and the excursion final is the gross minus the marked-up saving (150 − 15 = 135 = 150 × 0.9).
        assertThat(bd.excursionFinal()).isEqualTo(eur("135.00"));
        assertThat(bd.grandTotal()).isEqualTo(eur("135.00"));
    }

    @Test
    @Transactional
    void offerNeverDiscountsTheTransfer() {
        UUID id = seedExcursion("Offer With Transfer", ExcursionType.SHARED, TransferRequirement.OPTIONAL, null);
        openDailySchedule(id);
        adultRule(id, "50.00");
        attachCancellation(id);
        launchPercentageOffer(id, 10);
        Pickup pickup = seedAreaWithHotel("Offer");
        assignArea(id, pickup.areaId(), "10.00"); // 10/person transfer

        ExcursionBreakdown bd = addAndLoad(command(slug("Offer With Transfer"), pickup.hotelId(), 2, List.of()));

        assertThat(bd.excursionFinal()).isEqualTo(eur("135.00"));   // excursion after the 10 % offer
        assertLine(bd.transfer(), "20.00", "10.00", "30.00");       // 2 × 10 NET, marked up, no offer applied
        assertThat(bd.grandTotal()).isEqualTo(eur("165.00"));       // 135 + 30
    }

    @Test
    @Transactional
    void withoutAnOfferTheOfferLineIsAbsent() {
        UUID id = seedExcursion("No Offer", ExcursionType.SHARED, TransferRequirement.OPTIONAL, null);
        openDailySchedule(id);
        adultRule(id, "50.00");
        attachCancellation(id);

        ExcursionBreakdown bd = addAndLoad(command(slug("No Offer"), null, 2, List.of()));

        assertThat(bd.offer()).isNull();
        assertThat(bd.excursionFinal()).isEqualTo(bd.excursion().sales());
    }
}
