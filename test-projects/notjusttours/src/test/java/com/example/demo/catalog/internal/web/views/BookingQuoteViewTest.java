package com.example.demo.catalog.internal.web.views;

import static org.assertj.core.api.Assertions.assertThat;

import com.example.demo.catalog.internal.domain.commercials.BookingQuote;
import com.example.demo.catalog.internal.domain.excursion.ExcursionType;
import com.example.demo.catalog.internal.domain.excursion.children.ChildAgeBand;
import com.example.demo.catalog.internal.domain.excursion.children.ChildrenPolicy;
import com.example.demo.catalog.internal.domain.excursion.children.ChildrenPolicyUsage;
import com.example.demo.catalog.internal.domain.excursion.confirmation.ConfirmationMode;
import com.example.demo.catalog.internal.domain.excursion.transfer.TransferRequirement;
import com.example.demo.catalog.internal.domain.commercials.pricing.Party;
import com.example.demo.shared.domain.money.Currency;
import com.example.demo.shared.domain.money.Money;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.json.JsonMapper;

/** Unit tests for {@link BookingQuoteView} — the adult/child/group breakdown, the transfer surcharge, and totals. */
class BookingQuoteViewTest {

    private static final LocalDate DATE = LocalDate.of(2026, 8, 12);
    private static final UUID EXCURSION_ID = UUID.randomUUID();
    private static final UUID SUPPLIER_ID = UUID.randomUUID();
    private static final UUID SCHEDULE_ID = UUID.randomUUID();
    private static final UUID RULE_ID = UUID.randomUUID();
    private static final UUID AREA_ID = UUID.randomUUID();
    private static final JsonMapper JSON = JsonMapper.builder().build();

    private static Money eur(String amount) {
        return Money.of(new BigDecimal(amount), Currency.EUR);
    }

    private static ChildAgeBand youngBand() {
        return new ChildAgeBand("Young child", 0, 5, 50, 0);
    }

    private static ChildrenPolicy policy(ChildrenPolicyUsage usage) {
        return ChildrenPolicy.create("Kids", usage, List.of(youngBand()));
    }

    /** Base builder for a Shared quote; caller supplies the child fares, net, transfer and children policy. */
    private static BookingQuote shared(Party party, List<BookingQuote.ChildFare> childFares, Money net,
            BookingQuote.Transfer transfer, ChildrenPolicy childrenPolicy) {
        return new BookingQuote(EXCURSION_ID, SUPPLIER_ID, ExcursionType.SHARED, Currency.EUR, DATE, DATE, "09:00",
                party, SCHEDULE_ID, 20, RULE_ID, eur("50.00"), childFares, net, null, null,
                TransferRequirement.OPTIONAL, ConfirmationMode.INSTANT, transfer, childrenPolicy, null,
                java.time.ZoneId.of("Africa/Cairo"));
    }

    @Test
    void ofBreaksDownSharedAdultsAndChildFares() {
        ChildrenPolicy kids = policy(ChildrenPolicyUsage.EXCURSION);
        List<BookingQuote.ChildFare> fares = List.of(
                new BookingQuote.ChildFare(4, kids.bands().get(0), eur("25.00")), // covered → valid child
                new BookingQuote.ChildFare(10, null, eur("50.00")));              // uncovered → priced as adult
        BookingQuoteView view = BookingQuoteView.of(
                shared(new Party(2, List.of(4, 10)), fares, eur("175.00"), null, kids));

        assertThat(view.excursionType()).isEqualTo(ExcursionType.SHARED);
        assertThat(view.adultNet()).isEqualByComparingTo("50.00");
        assertThat(view.adults()).isEqualTo(2);
        assertThat(view.adultsTotal()).isEqualByComparingTo("100.00");
        assertThat(view.groupNet()).isNull();
        assertThat(view.subtotal()).isNull(); // no transfer ⇒ no separate subtotal
        assertThat(view.total()).isEqualByComparingTo("175.00");
        assertThat(view.transfer()).isNull();
        assertThat(view.childrenPolicy().name()).isEqualTo("Kids");

        BookingQuoteView.ChildFare covered = view.children().get(0);
        assertThat(covered.pricedAsAdult()).isFalse();
        assertThat(covered.band().percentage()).isEqualTo(50);
        assertThat(covered.net()).isEqualByComparingTo("25.00");

        BookingQuoteView.ChildFare uncovered = view.children().get(1);
        assertThat(uncovered.pricedAsAdult()).isTrue();
        assertThat(uncovered.band()).isNull();
        assertThat(uncovered.net()).isEqualByComparingTo("50.00");
    }

    @Test
    void ofPricesPrivateAsWholeGroup() {
        BookingQuote quote = new BookingQuote(EXCURSION_ID, SUPPLIER_ID, ExcursionType.PRIVATE, Currency.EUR, DATE, DATE, "10:00",
                new Party(3, List.of()), SCHEDULE_ID, 8, RULE_ID, null, List.of(), eur("200.00"),
                null, null, TransferRequirement.OPTIONAL, ConfirmationMode.INSTANT, null, null, null,
                java.time.ZoneId.of("Africa/Cairo"));

        BookingQuoteView view = BookingQuoteView.of(quote);

        assertThat(view.excursionType()).isEqualTo(ExcursionType.PRIVATE);
        assertThat(view.groupNet()).isEqualByComparingTo("200.00");
        assertThat(view.total()).isEqualByComparingTo("200.00");
        assertThat(view.adultNet()).isNull();
        assertThat(view.adults()).isNull();
        assertThat(view.children()).isEmpty();
        assertThat(view.transfer()).isNull();
        assertThat(view.offerSaving()).isNull(); // no offer ⇒ the after-offer figures are absent
        assertThat(view.netAfterOffer()).isNull();
        assertThat(view.totalAfterOffer()).isNull();
    }

    @Test
    void ofSurfacesTheOfferSavingWithoutMovingTheNetOrDiscountingTransfer() {
        UUID offerId = UUID.randomUUID();
        // 2 adults @ 50 = 100 excursion NET; a 10.00 offer saving; a 20.00 transfer (never discounted by the offer).
        BookingQuote.Transfer transfer = BookingQuote.Transfer.priced(AREA_ID, eur("10.00"), List.of(),
                eur("20.00"), null, 30, 45);
        BookingQuote quote = new BookingQuote(EXCURSION_ID, SUPPLIER_ID, ExcursionType.SHARED, Currency.EUR, DATE, DATE, "09:00",
                new Party(2, List.of()), SCHEDULE_ID, 20, RULE_ID, eur("50.00"), List.of(), eur("100.00"),
                offerId, eur("10.00"), TransferRequirement.OPTIONAL, ConfirmationMode.INSTANT, transfer, null, null,
                java.time.ZoneId.of("Africa/Cairo"));

        BookingQuoteView view = BookingQuoteView.of(quote);

        // The NET figures stay whole (offer not subtracted)
        assertThat(view.subtotal()).isEqualByComparingTo("100.00");
        assertThat(view.total()).isEqualByComparingTo("120.00"); // 100 net + 20 transfer
        // The offer is surfaced beside them, with the discounted amounts (transfer excluded from the discount)
        assertThat(view.offerId()).isEqualTo(offerId);
        assertThat(view.offerSaving()).isEqualByComparingTo("10.00");
        assertThat(view.netAfterOffer()).isEqualByComparingTo("90.00"); // 100 − 10
        assertThat(view.totalAfterOffer()).isEqualByComparingTo("110.00"); // 90 + 20 transfer
    }

    @Test
    void ofAddsTransferSurchargeToTheTotal() {
        // Excursion has no child policy: the child pays the full adult NET for the excursion (net 150). A TRANSFER
        // policy discounts the child's transfer share (10.00 → 5.00). Transfer total = 2×10 + 5 = 25; grand = 175.
        ChildrenPolicy transferKids = policy(ChildrenPolicyUsage.TRANSFER);
        BookingQuote.Transfer transfer = BookingQuote.Transfer.priced(AREA_ID, eur("10.00"),
                List.of(new BookingQuote.ChildFare(4, transferKids.bands().get(0), eur("5.00"))),
                eur("25.00"), transferKids, 30, 45);
        List<BookingQuote.ChildFare> excursionFares =
                List.of(new BookingQuote.ChildFare(4, null, eur("50.00"))); // uncovered by the excursion policy
        BookingQuoteView view = BookingQuoteView.of(
                shared(new Party(2, List.of(4)), excursionFares, eur("150.00"), transfer, null));

        assertThat(view.subtotal()).isEqualByComparingTo("150.00"); // excursion NET before transfer
        assertThat(view.total()).isEqualByComparingTo("175.00");    // 150 + 25 transfer

        BookingQuoteView.Transfer t = view.transfer();
        assertThat(t.available()).isTrue();
        assertThat(t.message()).isNull();
        assertThat(t.areaId()).isEqualTo(AREA_ID);
        assertThat(t.perPerson()).isEqualByComparingTo("10.00");
        assertThat(t.adults()).isEqualTo(2);
        assertThat(t.adultsTotal()).isEqualByComparingTo("20.00");
        assertThat(t.total()).isEqualByComparingTo("25.00");
        assertThat(t.children().get(0).age()).isEqualTo(4);
        assertThat(t.children().get(0).pricedAsAdult()).isFalse();
        assertThat(t.children().get(0).net()).isEqualByComparingTo("5.00");
        assertThat(t.childrenPolicy().name()).isEqualTo("Kids");
    }

    @Test
    void ofFlagsAnUnavailableTransferAreaWithoutChangingTheTotal() {
        BookingQuoteView view = BookingQuoteView.of(shared(new Party(2, List.of()), List.of(), eur("100.00"),
                BookingQuote.Transfer.unavailable(AREA_ID), null));

        assertThat(view.total()).isEqualByComparingTo("100.00"); // transfer not priced ⇒ excursion NET only
        assertThat(view.subtotal()).isNull();
        BookingQuoteView.Transfer t = view.transfer();
        assertThat(t.available()).isFalse();
        assertThat(t.message()).contains("not available");
        assertThat(t.perPerson()).isNull();
        assertThat(t.total()).isNull();
    }

    @Test
    void sharedQuoteWithoutChildrenOrTransferOmitsThoseFields() {
        String json = JSON.writeValueAsString(BookingQuoteView.of(
                shared(new Party(2, List.of()), List.of(), eur("100.00"), null, null)));

        assertThat(json).doesNotContain("children");      // NON_EMPTY drops the empty child list
        assertThat(json).doesNotContain("childrenPolicy"); // NON_NULL drops the absent policy
        assertThat(json).doesNotContain("transfer");       // NON_NULL drops the absent transfer
        assertThat(json).doesNotContain("subtotal");       // absent when there is no transfer
        assertThat(json).contains("\"adultsTotal\":100.00");
    }
}
