package com.example.demo.catalog.internal.application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.example.demo.catalog.internal.application.usecases.commercial.offer.LaunchOfferUseCase;
import com.example.demo.catalog.internal.application.usecases.commercial.pricing.IntroducePriceRuleUseCase;
import com.example.demo.catalog.internal.domain.commercials.offer.OfferInput;
import com.example.demo.catalog.internal.domain.commercials.offer.OfferKind;
import com.example.demo.catalog.internal.application.usecases.commercial.quoting.BookingQuoteUseCase;
import com.example.demo.catalog.internal.application.usecases.commercial.quoting.QuotingException;
import com.example.demo.catalog.internal.application.usecases.commercial.schedule.OpenScheduleUseCase;
import com.example.demo.catalog.internal.domain.commercials.BookingQuotationException;
import com.example.demo.catalog.internal.domain.commercials.BookingQuote;
import com.example.demo.catalog.internal.domain.commercials.BookingRequest;
import com.example.demo.catalog.internal.domain.commercials.pricing.GroupBracketInput;
import com.example.demo.catalog.internal.domain.commercials.pricing.Party;
import com.example.demo.catalog.internal.domain.commercials.pricing.PriceRuleInput;
import com.example.demo.catalog.internal.domain.commercials.schedule.CapacityKind;
import com.example.demo.catalog.internal.domain.commercials.schedule.PatternKind;
import com.example.demo.catalog.internal.domain.commercials.schedule.ScheduleInput;
import com.example.demo.catalog.internal.domain.excursion.Excursion;
import com.example.demo.catalog.internal.domain.excursion.ExcursionType;
import com.example.demo.catalog.internal.domain.excursion.SupplierInfo;
import com.example.demo.catalog.internal.domain.excursion.children.ChildAgeBand;
import com.example.demo.catalog.internal.domain.excursion.children.ChildrenPolicy;
import com.example.demo.catalog.internal.domain.excursion.children.ChildrenPolicyUsage;
import com.example.demo.catalog.internal.domain.excursion.transfer.PickupTimeWindow;
import com.example.demo.catalog.internal.domain.excursion.transfer.TransferEdit;
import com.example.demo.catalog.internal.domain.excursion.transfer.TransferRequirement;
import com.example.demo.catalog.internal.queries.ExcursionQueries;
import com.example.demo.language.Language;
import com.example.demo.shared.domain.Result;
import com.example.demo.shared.domain.i18n.Translated;
import com.example.demo.shared.domain.money.Currency;
import com.example.demo.shared.domain.money.Money;
import jakarta.persistence.EntityManager;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.transaction.annotation.Transactional;

/**
 * End-to-end tests for {@link BookingQuoteUseCase}: it loads the commercials aggregate, which combines its pricing
 * with the excursion's policies (child fares + transfer) into a full {@link BookingQuote}.
 */
@SpringBootTest
class BookingQuoteUseCaseIntegrationTest {

    private static final LocalDate DEPARTURE = LocalDate.now().plusDays(30); // clears the 7-day booking lead
    private static final LocalDate BOOKING = LocalDate.now();

    @Autowired
    EntityManager em;

    @Autowired
    ExcursionQueries queries;

    @Autowired
    OpenScheduleUseCase openSchedule;

    @Autowired
    IntroducePriceRuleUseCase introducePriceRule;

    @Autowired
    LaunchOfferUseCase launchOffer;

    @Autowired
    BookingQuoteUseCase bookingQuote;

    /** Run the use case and unwrap the success (a load failure is a test error). */
    private BookingQuote quote(UUID excursionId, BookingRequest request) {
        return bookingQuote.execute(BookingQuoteUseCase.Command.of(excursionId, request))
                .fold(success -> success, failure -> {
                    throw new AssertionError("unexpected quoting failure: " + failure);
                });
    }

    private UUID seedExcursion(String title, ExcursionType type, TransferRequirement requirement,
            ChildrenPolicy childrenPolicy) {
        var builder = Excursion.builder(
                        new Translated<>(Map.of(Language.ENGLISH, title)),
                        type, requirement, SupplierInfo.of(UUID.randomUUID()), Currency.EUR);
        if (childrenPolicy != null) {
            builder.childrenPolicies(List.of(childrenPolicy));
        }
        Excursion excursion = builder.build();
        // Quoting refuses an unpublished excursion (A1) and these tests quote as a customer, so walk the real
        // lifecycle: a freshly built excursion is DRAFT, and publish() only accepts PENDING / UNPUBLISHED.
        excursion.submitForReview();
        excursion.publish("fixture");
        em.persist(excursion);
        em.flush();
        return queries.bySlug(slug(title)).orElseThrow().id();
    }

    private UUID seedExcursion(String title, ExcursionType type, ChildrenPolicy childrenPolicy) {
        return seedExcursion(title, type, TransferRequirement.OPTIONAL, childrenPolicy);
    }

    private static String slug(String title) {
        return title.toLowerCase().replace(' ', '-');
    }

    private void openDailySchedule(UUID excursionId) {
        openSchedule.execute(new OpenScheduleUseCase.Command(excursionId, new ScheduleInput(
                PatternKind.DAILY, Set.of(), 1, List.of(), null, null,
                List.of("09:00"), CapacityKind.PER_DEPARTURE, 20, null, null)));
    }

    private void introduceAdultRule(UUID excursionId, String pricePerPerson) {
        introducePriceRule.execute(new IntroducePriceRuleUseCase.Command(excursionId,
                new PriceRuleInput(pricePerPerson, List.of(), DEPARTURE, null, null, null, List.of(), 0)));
    }

    /** Assign a per-area transfer rule priced in the excursion's currency. */
    private void assignArea(UUID excursionId, UUID areaId, String amount) {
        Excursion excursion = em.find(Excursion.class, excursionId);
        excursion.updateTransfer(new TransferEdit.AssignArea(areaId, new BigDecimal(amount), PickupTimeWindow.of(30, 45)));
        // Editing transfer config demotes a published excursion. These tests quote as a customer, which now requires
        // publication (A1), so restore it — UNPUBLISHED → PUBLISHED is legal.
        if (!excursion.isPublished()) {
            excursion.publish("fixture");
        }
        em.flush();
    }

    @Test
    @Transactional
    void sharedBookingQuotePricesAdultsAndChildBands() {
        ChildrenPolicy kids = ChildrenPolicy.create("Kids", ChildrenPolicyUsage.EXCURSION,
                List.of(new ChildAgeBand("Young child", 0, 5, 50, 0))); // 0–5 pays 50% of the adult rate
        UUID excursionId = seedExcursion("BQ Shared Test", ExcursionType.SHARED, kids);
        openDailySchedule(excursionId);
        Result<UUID, ?> rule = introducePriceRule.execute(new IntroducePriceRuleUseCase.Command(excursionId,
                new PriceRuleInput("50.00", List.of(), DEPARTURE, null, null, null, List.of(), 0)));
        assertThat(rule).isInstanceOf(Result.Success.class);
        em.flush();

        // 2 adults + one 4-year-old (falls in the 0–5 band → 50%).
        BookingRequest request =
                new BookingRequest(DEPARTURE, BOOKING, "09:00", new Party(2, List.of(4)), null);

        BookingQuote quote = quote(excursionId, request);

        assertThat(quote.excursionType()).isEqualTo(ExcursionType.SHARED);
        assertThat(quote.currency()).isEqualTo(Currency.EUR);
        assertThat(quote.scheduleId()).isNotNull();
        assertThat(quote.priceRuleId()).isNotNull();
        assertThat(quote.seats()).isEqualTo(20);
        assertThat(quote.adultNet()).isEqualTo(Money.of(new BigDecimal("50.00"), Currency.EUR));
        assertThat(quote.childFares()).hasSize(1);
        BookingQuote.ChildFare child = quote.childFares().get(0);
        assertThat(child.age()).isEqualTo(4);
        assertThat(child.band().percentage()).isEqualTo(50);
        assertThat(child.net()).isEqualTo(Money.of(new BigDecimal("25.00"), Currency.EUR));
        // 50.00 × 2 adults + 25.00 child = 125.00
        assertThat(quote.net()).isEqualTo(Money.of(new BigDecimal("125.00"), Currency.EUR));
        assertThat(quote.offerId()).isNull();
        assertThat(quote.transferRequirement()).isEqualTo(TransferRequirement.OPTIONAL);
        assertThat(quote.transfer()).isNull(); // no pickup area requested
        assertThat(quote.childrenPolicy()).isNotNull();
    }

    @Test
    @Transactional
    void privateBookingQuoteUsesTheGroupFlatPrice() {
        UUID excursionId = seedExcursion("BQ Private Test", ExcursionType.PRIVATE, null);
        openDailySchedule(excursionId);
        introducePriceRule.execute(new IntroducePriceRuleUseCase.Command(excursionId, new PriceRuleInput(
                null, List.of(new GroupBracketInput(1, 4, "200.00", "0.00")), DEPARTURE, null, null, null, List.of(), 0)));
        em.flush();

        BookingRequest request =
                new BookingRequest(DEPARTURE, BOOKING, "09:00", new Party(3, List.of()), null);

        BookingQuote quote = quote(excursionId, request);

        assertThat(quote.excursionType()).isEqualTo(ExcursionType.PRIVATE);
        assertThat(quote.adultNet()).isNull();
        assertThat(quote.childFares()).isEmpty();
        assertThat(quote.net()).isEqualTo(Money.of(new BigDecimal("200.00"), Currency.EUR)); // flat 1–4 bracket
    }

    @Test
    @Transactional
    void rejectsADepartureWithinTheReleaseWindow() {
        UUID excursionId = seedExcursion("BQ Unbookable Test", ExcursionType.SHARED, null);
        openDailySchedule(excursionId);
        introduceAdultRule(excursionId, "50.00");
        em.flush();

        // Tomorrow is inside the schedule's default 7-day booking lead → produced but not yet released.
        BookingRequest request =
                new BookingRequest(LocalDate.now().plusDays(1), BOOKING, "09:00", new Party(2, List.of()), null);

        assertThatThrownBy(() -> bookingQuote.execute(BookingQuoteUseCase.Command.of(excursionId, request)))
                .isInstanceOf(BookingQuotationException.WithinReleaseWindow.class);
    }

    @Test
    @Transactional
    void rejectsAPartyLargerThanTheProducedSeats() {
        UUID excursionId = seedExcursion("BQ Allotment Test", ExcursionType.SHARED, null);
        openDailySchedule(excursionId); // 20 seats
        introduceAdultRule(excursionId, "50.00");
        em.flush();

        // 23 adults + a child = 24 pax > 20 seats.
        BookingRequest request =
                new BookingRequest(DEPARTURE, BOOKING, "09:00", new Party(23, List.of(17)), null);

        assertThatThrownBy(() -> bookingQuote.execute(BookingQuoteUseCase.Command.of(excursionId, request)))
                .isInstanceOf(BookingQuotationException.NoAvailability.class);
    }

    @Test
    @Transactional
    void requiredTransferWithoutAPickupAreaIsRejected() {
        UUID excursionId = seedExcursion("BQ Required Transfer Test", ExcursionType.SHARED,
                TransferRequirement.REQUIRED, null);
        openDailySchedule(excursionId);
        introduceAdultRule(excursionId, "50.00");
        em.flush();

        BookingRequest request =
                new BookingRequest(DEPARTURE, BOOKING, "09:00", new Party(2, List.of()), null); // no pickup area

        assertThatThrownBy(() -> bookingQuote.execute(BookingQuoteUseCase.Command.of(excursionId, request)))
                .isInstanceOf(BookingQuotationException.TransferAreaRequired.class);
    }

    @Test
    @Transactional
    void optionalTransferWithAnUnknownAreaIsMarkedUnavailable() {
        UUID excursionId = seedExcursion("BQ Unknown Area Test", ExcursionType.SHARED, null);
        openDailySchedule(excursionId);
        introduceAdultRule(excursionId, "50.00");
        em.flush();

        BookingRequest request = new BookingRequest(
                DEPARTURE, BOOKING, "09:00", new Party(2, List.of()), UUID.randomUUID()); // area not covered

        BookingQuote quote = quote(excursionId, request);

        assertThat(quote.transfer()).isNotNull();
        assertThat(quote.transfer().available()).isFalse();
        assertThat(quote.transfer().total()).isNull();
        assertThat(quote.net()).isEqualTo(Money.of(new BigDecimal("100.00"), Currency.EUR)); // transfer not added
    }

    @Test
    @Transactional
    void transferIsPricedPerPersonWithTheTransferChildBand() {
        // A TRANSFER-usage policy prices transfer children; the excursion itself has no child policy, so the child
        // pays the full adult NET for the excursion but a discounted share of the transfer.
        ChildrenPolicy transferKids = ChildrenPolicy.create("Transfer kids", ChildrenPolicyUsage.TRANSFER,
                List.of(new ChildAgeBand("Young child", 0, 5, 50, 0)));
        UUID excursionId = seedExcursion("BQ Transfer Priced Test", ExcursionType.SHARED, transferKids);
        openDailySchedule(excursionId);
        introduceAdultRule(excursionId, "50.00");
        UUID areaId = UUID.randomUUID();
        assignArea(excursionId, areaId, "10.00");

        BookingRequest request =
                new BookingRequest(DEPARTURE, BOOKING, "09:00", new Party(2, List.of(4)), areaId);

        BookingQuote quote = quote(excursionId, request);

        // Excursion NET: 2 × 50 + one uncovered child at the full adult 50 = 150 (transfer policy does not apply here).
        assertThat(quote.net()).isEqualTo(Money.of(new BigDecimal("150.00"), Currency.EUR));

        BookingQuote.Transfer transfer = quote.transfer();
        assertThat(transfer.available()).isTrue();
        assertThat(transfer.perPerson()).isEqualTo(Money.of(new BigDecimal("10.00"), Currency.EUR));
        // Transfer: 2 adults × 10 + child(4) at the 50% transfer band (5.00) = 25.00.
        assertThat(transfer.total()).isEqualTo(Money.of(new BigDecimal("25.00"), Currency.EUR));
        assertThat(transfer.childFares()).hasSize(1);
        assertThat(transfer.childFares().get(0).net()).isEqualTo(Money.of(new BigDecimal("5.00"), Currency.EUR));
        assertThat(transfer.childFares().get(0).band()).isNotNull();
        assertThat(transfer.childrenPolicy()).isNotNull();
    }

    @Test
    @Transactional
    void theOfferSavingIsResolvedAgainstTheChildDiscountedNetNotTheAdultBase() {
        // D1: the saving used to be resolved against rule.baseCost(party) — every child charged as a full adult —
        // while net has the child bands applied, and the contract says the saving is subtracted from net. 1 adult +
        // 2 children in a 50% band at unit 100: base 300, net 200. A 20% offer used to yield 60 (30% of the net);
        // a 90% one would have exceeded the net and made the total negative.
        ChildrenPolicy half = ChildrenPolicy.create("Half price", ChildrenPolicyUsage.EXCURSION,
                List.of(new ChildAgeBand("Young child", 0, 10, 50, 0)));
        UUID excursionId = seedExcursion("BQ Offer Base Test", ExcursionType.SHARED, half);
        openDailySchedule(excursionId);
        introduceAdultRule(excursionId, "100.00");
        launchOffer.execute(new LaunchOfferUseCase.Command(excursionId, new OfferInput(
                OfferKind.PERCENTAGE_DISCOUNT, 20, null, 0,
                DEPARTURE.minusDays(1), DEPARTURE.plusDays(1),
                BOOKING.minusDays(1), BOOKING.plusDays(1), List.of(), 0)));
        em.flush();

        BookingQuote quote = quote(excursionId,
                new BookingRequest(DEPARTURE, BOOKING, "09:00", new Party(1, List.of(4, 6)), null));

        assertThat(quote.net()).isEqualTo(Money.of(new BigDecimal("200.00"), Currency.EUR)); // 100 + 50 + 50
        assertThat(quote.offerSaving()).isEqualTo(Money.of(new BigDecimal("40.00"), Currency.EUR)); // 20% of 200
        // The load-bearing property: the saving can never exceed what it is subtracted from.
        assertThat(quote.offerSaving().amount()).isLessThanOrEqualTo(quote.net().amount());
    }

    @Test
    @Transactional
    void aFixedOfferIsClampedAtTheChildDiscountedNet() {
        ChildrenPolicy half = ChildrenPolicy.create("Half price", ChildrenPolicyUsage.EXCURSION,
                List.of(new ChildAgeBand("Young child", 0, 10, 50, 0)));
        UUID excursionId = seedExcursion("BQ Offer Clamp Test", ExcursionType.SHARED, half);
        openDailySchedule(excursionId);
        introduceAdultRule(excursionId, "100.00");
        // A 250 deduction sits between the party net (200) and the pre-child-discount base (300): before the fix it
        // was clamped at 300 and handed back whole, exceeding the net it is subtracted from.
        launchOffer.execute(new LaunchOfferUseCase.Command(excursionId, new OfferInput(
                OfferKind.MINUS_PRICE, 0, "250.00", 0,
                DEPARTURE.minusDays(1), DEPARTURE.plusDays(1),
                BOOKING.minusDays(1), BOOKING.plusDays(1), List.of(), 0)));
        em.flush();

        BookingQuote quote = quote(excursionId,
                new BookingRequest(DEPARTURE, BOOKING, "09:00", new Party(1, List.of(4, 6)), null));

        assertThat(quote.net()).isEqualTo(Money.of(new BigDecimal("200.00"), Currency.EUR));
        assertThat(quote.offerSaving().amount()).isLessThanOrEqualTo(quote.net().amount());
    }

    @Test
    @Transactional
    void aFixedPriceOfferIsPerPersonAndChildBandsLayerOnTheOfferPrice() {
        // FIXED_PRICE means "this price per person" for a per-person excursion: each adult pays the offer price,
        // and a child band takes its share OF the offer price (as the calendar's perPersonFinal and the storefront
        // compose it). Resolved against the party net instead (D1's first fix), apply() returned the fixed amount
        // once for the whole party — 2 adults on the live scuba excursion were quoted one seat's price.
        ChildrenPolicy half = ChildrenPolicy.create("Half price", ChildrenPolicyUsage.EXCURSION,
                List.of(new ChildAgeBand("Young child", 0, 10, 50, 0)));
        UUID excursionId = seedExcursion("BQ Fixed Price Per Person Test", ExcursionType.SHARED, half);
        openDailySchedule(excursionId);
        introduceAdultRule(excursionId, "100.00");
        launchOffer.execute(new LaunchOfferUseCase.Command(excursionId, new OfferInput(
                OfferKind.FIXED_PRICE, 0, "80.00", 0,
                DEPARTURE.minusDays(1), DEPARTURE.plusDays(1),
                BOOKING.minusDays(1), BOOKING.plusDays(1), List.of(), 0)));
        em.flush();

        BookingQuote quote = quote(excursionId,
                new BookingRequest(DEPARTURE, BOOKING, "09:00", new Party(1, List.of(6)), null));

        assertThat(quote.net()).isEqualTo(Money.of(new BigDecimal("150.00"), Currency.EUR)); // 100 + 50
        // Discounted party: adult 80 + child 40 (50% of the offer price) = 120 → saving 30.
        assertThat(quote.offerSaving()).isEqualTo(Money.of(new BigDecimal("30.00"), Currency.EUR));
    }

    @Test
    @Transactional
    void anUnpublishedExcursionCannotBeQuotedButAnAdminMayPreviewIt() {
        // A1: QuotingException.NotPublished was defined, mapped to 404 by the advice and to Failure.NOT_PUBLISHED by
        // the cart-facing adapter — and never thrown. The cart pricing path resolves a slug straight to commercials
        // with no status filter, so anyone who knew a slug could price an unpublished excursion into their cart.
        UUID excursionId = seedExcursion("BQ Unpublished Test", ExcursionType.SHARED, null);
        openDailySchedule(excursionId);
        introducePriceRule.execute(new IntroducePriceRuleUseCase.Command(excursionId,
                new PriceRuleInput("50.00", List.of(), DEPARTURE, null, null, null, List.of(), 0)));
        em.find(Excursion.class, excursionId).unpublish("taken down");
        em.flush();

        BookingRequest request = new BookingRequest(DEPARTURE, BOOKING, "09:00", new Party(2, List.of()), null);

        Result<BookingQuote, QuotingException> refused =
                bookingQuote.execute(BookingQuoteUseCase.Command.of(excursionId, request));
        QuotingException failure = refused.fold(success -> null, reason -> reason);
        assertThat(failure).isInstanceOf(QuotingException.NotPublished.class);

        // The admin preview path still prices it — that is what ignorePublished is for.
        assertThat(bookingQuote.execute(BookingQuoteUseCase.Command.of(excursionId, request, true)))
                .isInstanceOf(Result.Success.class);
    }
}