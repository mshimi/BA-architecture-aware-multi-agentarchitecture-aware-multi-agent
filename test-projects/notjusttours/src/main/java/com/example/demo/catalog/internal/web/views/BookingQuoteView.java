package com.example.demo.catalog.internal.web.views;

import static com.example.demo.catalog.internal.web.views.RateCalendarView.amount;

import com.example.demo.catalog.internal.domain.commercials.BookingQuote;
import com.example.demo.catalog.internal.domain.excursion.ExcursionType;
import com.example.demo.catalog.internal.domain.excursion.children.ChildAgeBand;
import com.example.demo.catalog.internal.domain.excursion.children.ChildrenPolicy;
import com.example.demo.shared.domain.money.Currency;
import com.fasterxml.jackson.annotation.JsonInclude;
import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;

/**
 * The response view for {@link BookingQuoteUseCase} — one booking's full NET breakdown. Per-person (Shared) fills
 * {@code adultNet} / {@code adults} / {@code adultsTotal} and one {@link ChildFare} per child; group (Private)
 * fills {@code groupNet}. When a pickup area was requested the {@link Transfer} surcharge is priced beside it and
 * {@code subtotal} (excursion NET) + {@code transfer.total} sum into {@code total}; otherwise {@code total} is the
 * excursion NET alone. Money is flattened to a plain {@link BigDecimal} beside the shared {@link #currency}.
 *
 * <p>When an offer applies, its {@code offerSaving} plus the discounted {@code netAfterOffer} (excursion NET − saving)
 * and {@code totalAfterOffer} (that + transfer) are surfaced too — the NET figures above are left whole (the offer is
 * a customer-gross discount, not a NET reduction), so the client can show the saving without the NET moving. All
 * three are absent when no offer applies.
 */
@JsonInclude(JsonInclude.Include.NON_NULL)
public record BookingQuoteView(
        Currency currency,
        ExcursionType excursionType,
        UUID scheduleId,
        int seats,
        UUID priceRuleId,
        UUID offerId,
        // How much the resolved offer would take off the price; absent when no offer applies. The NET below is left
        // whole (the offer is not subtracted from it) — the *AfterOffer figures show the discounted amounts.
        BigDecimal offerSaving,
        // Shared (per-person): the per-adult unit, the adult head count, and their subtotal.
        BigDecimal adultNet,
        Integer adults,
        BigDecimal adultsTotal,
        // Shared: one line per child — the band that priced them, or priced-as-adult when their age is uncovered.
        @JsonInclude(JsonInclude.Include.NON_EMPTY) List<ChildFare> children,
        // Private (group brackets): the whole-group flat NET.
        BigDecimal groupNet,
        // The excursion NET after the offer's saving (excludes transfer); absent when no offer applies.
        BigDecimal netAfterOffer,
        // The excursion NET before transfer — present only when a transfer surcharge is added.
        BigDecimal subtotal,
        // The transfer surcharge for the requested pickup area — present only when a pickup area was requested.
        Transfer transfer,
        // The grand total party NET: the excursion NET plus any transfer surcharge.
        BigDecimal total,
        // The grand total after the offer's saving (netAfterOffer + transfer); absent when no offer applies.
        BigDecimal totalAfterOffer,
        // The excursion children policy that priced the party's children; absent when the party has none.
        ChildrenPolicyRef childrenPolicy) {

    public static BookingQuoteView of(BookingQuote quote) {
        boolean perPerson = quote.adultNet() != null; // Shared prices a per-adult unit; Private prices the whole group
        BigDecimal adultNet = amount(quote.adultNet());
        int adults = quote.party().adults();
        List<ChildFare> children = quote.childFares().stream().map(BookingQuoteView::childFare).toList();

        Transfer transfer = transferView(quote.transfer(), adults);
        BigDecimal excursionNet = amount(quote.net());
        BigDecimal transferTotal =
                quote.transfer() == null ? null : amount(quote.transfer().total()); // null for a not-covered area
        BigDecimal subtotal = transferTotal == null ? null : excursionNet;
        BigDecimal total = transferTotal == null ? excursionNet : excursionNet.add(transferTotal);

        // The offer is resolved but not subtracted from the NET; surface how much it saves plus the discounted
        // excursion NET and grand total (transfer is never discounted by the excursion offer). Absent when none.
        BigDecimal offerSaving = amount(quote.offerSaving());
        BigDecimal netAfterOffer = offerSaving == null ? null : excursionNet.subtract(offerSaving).max(BigDecimal.ZERO);
        BigDecimal totalAfterOffer = netAfterOffer == null ? null
                : (transferTotal == null ? netAfterOffer : netAfterOffer.add(transferTotal));

        return new BookingQuoteView(
                quote.currency(),
                quote.excursionType(),
                quote.scheduleId(),
                quote.seats(),
                quote.priceRuleId(),
                quote.offerId(),
                offerSaving,
                adultNet,
                perPerson ? adults : null,
                perPerson ? adultNet.multiply(BigDecimal.valueOf(adults)) : null,
                children,
                perPerson ? null : excursionNet,
                netAfterOffer,
                subtotal,
                transfer,
                total,
                totalAfterOffer,
                childrenPolicyRef(quote.childrenPolicy()));
    }

    // ── mapping helpers ──────────────────────────────────────────────────────────────────────────────

    private static Transfer transferView(BookingQuote.Transfer source, int adults) {
        if (source == null) {
            return null; // no pickup area requested
        }
        if (!source.available()) {
            return new Transfer(source.areaId(), false,
                    "Transfer is not available for the requested pickup area — no price could be resolved.",
                    null, null, null, List.of(), null, null);
        }
        BigDecimal perPerson = amount(source.perPerson());
        List<ChildFare> children = source.childFares().stream().map(BookingQuoteView::childFare).toList();
        return new Transfer(source.areaId(), true, null,
                perPerson, adults, perPerson.multiply(BigDecimal.valueOf(adults)),
                children, amount(source.total()), childrenPolicyRef(source.childrenPolicy()));
    }

    private static ChildFare childFare(BookingQuote.ChildFare source) {
        ChildAgeBand band = source.band();
        return new ChildFare(
                source.age(),
                band == null, // no covering age band ⇒ the child was charged the full adult / transfer NET
                band == null ? null : new Band(band.label(), band.ageFrom(), band.ageTo(), band.percentage()),
                amount(source.net()));
    }

    private static ChildrenPolicyRef childrenPolicyRef(ChildrenPolicy policy) {
        return policy == null ? null : new ChildrenPolicyRef(policy.id(), policy.name());
    }

    /**
     * One child's resolved NET: their age, whether they were priced as an adult (their age is not covered by any
     * band), the {@link Band} that applied (absent when priced as adult), and the amount they pay.
     */
    @JsonInclude(JsonInclude.Include.NON_NULL)
    public record ChildFare(int age, boolean pricedAsAdult, Band band, BigDecimal net) {
    }

    /** The children-policy age band that priced a child: its label, inclusive age range, and adult-price percentage. */
    public record Band(String label, int ageFrom, int ageTo, int percentage) {
    }

    /**
     * The transfer (hotel pickup) surcharge for the requested pickup area. When the area is not covered,
     * {@link #available()} is {@code false} with a {@link #message()} and no prices; otherwise each adult pays
     * {@link #perPerson()} and each child a {@link ChildFare} share (transfer children policy), summing to
     * {@link #total()}.
     */
    @JsonInclude(JsonInclude.Include.NON_NULL)
    public record Transfer(
            UUID areaId,
            boolean available,
            String message,
            BigDecimal perPerson,
            Integer adults,
            BigDecimal adultsTotal,
            @JsonInclude(JsonInclude.Include.NON_EMPTY) List<ChildFare> children,
            BigDecimal total,
            ChildrenPolicyRef childrenPolicy) {
    }

    /** The applicable children policy (id + name), carried when the party has children. */
    public record ChildrenPolicyRef(UUID id, String name) {
    }
}