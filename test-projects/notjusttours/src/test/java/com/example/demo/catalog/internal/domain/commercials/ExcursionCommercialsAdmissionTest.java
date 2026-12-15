package com.example.demo.catalog.internal.domain.commercials;

import static com.example.demo.catalog.internal.domain.commercials.CommercialsQuotingFixtures.dailySchedule;
import static com.example.demo.catalog.internal.domain.commercials.CommercialsQuotingFixtures.defaults;
import static com.example.demo.catalog.internal.domain.commercials.CommercialsQuotingFixtures.excursion;
import static com.example.demo.catalog.internal.domain.commercials.CommercialsQuotingFixtures.perPersonRule;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.example.demo.catalog.internal.domain.commercials.pricing.Party;
import com.example.demo.catalog.internal.domain.excursion.ChildAdmission;
import com.example.demo.catalog.internal.domain.excursion.ExcursionType;
import com.example.demo.catalog.internal.domain.excursion.PaxRange;
import java.time.LocalDate;
import java.util.List;
import org.junit.jupiter.api.Test;

/**
 * Unit tests for the admission gates in the booking-quote path: the excursion's {@link PaxRange} (party size)
 * and {@link ChildAdmission} (children allowed at all, minimum age) refuse a party the product excludes —
 * regardless of seats. Closes audit findings A2 / C1–C3: previously these fields were display-only and the
 * cart accepted a solo booking on a min-2 safari, a child on an adults-only charter and an under-age infant
 * (billed as a full adult). Pure in-memory aggregate — no Spring / DB.
 */
class ExcursionCommercialsAdmissionTest {

    private static final LocalDate DEPARTURE = LocalDate.now().plusDays(30);
    private static final LocalDate BOOKING = LocalDate.now();

    private static ExcursionCommercials commercials(PaxRange paxRange, ChildAdmission admission) {
        return new ExcursionCommercials(excursion(ExcursionType.SHARED, paxRange, admission),
                List.of(perPersonRule("50.00", DEPARTURE.minusDays(1))),
                List.of(dailySchedule(20, "09:00")), List.of(), List.of(), defaults());
    }

    private static BookingRequest request(Party party) {
        return new BookingRequest(DEPARTURE, BOOKING, "09:00", party, null);
    }

    @Test
    void aPartyBelowTheMinimumIsRefused() {
        ExcursionCommercials com = commercials(new PaxRange(2, null), ChildAdmission.defaultAdmission());

        assertThatThrownBy(() -> com.bookingQuote(request(new Party(1, List.of())), TestTime.NOW))
                .isInstanceOf(BookingQuotationException.PartyOutsidePaxRange.class)
                .hasMessageContaining("party of 1")
                .hasMessageContaining("2+");
    }

    @Test
    void aPartyAboveTheMaximumIsRefusedEvenWithSeatsFree() {
        ExcursionCommercials com = commercials(new PaxRange(1, 10), ChildAdmission.defaultAdmission());

        // 12 people, 20 seats — the seats would fit, but the product carries at most 10 per booking.
        assertThatThrownBy(() -> com.bookingQuote(request(new Party(12, List.of())), TestTime.NOW))
                .isInstanceOf(BookingQuotationException.PartyOutsidePaxRange.class)
                .hasMessageContaining("1–10");
    }

    @Test
    void aPartyInsideTheRangeQuotes() {
        ExcursionCommercials com = commercials(new PaxRange(2, 10), ChildAdmission.defaultAdmission());

        assertThatCode(() -> com.bookingQuote(request(new Party(2, List.of())), TestTime.NOW)).doesNotThrowAnyException();
    }

    @Test
    void childrenAreRefusedWhenTheExcursionDoesNotAdmitThem() {
        ExcursionCommercials com = commercials(PaxRange.defaultRange(), new ChildAdmission(false, 16));

        assertThatThrownBy(() -> com.bookingQuote(request(new Party(2, List.of(10))), TestTime.NOW))
                .isInstanceOf(BookingQuotationException.ChildrenNotAdmitted.class)
                .hasMessageContaining("does not admit children");
    }

    @Test
    void aChildBelowTheMinimumAgeIsRefusedWithTheOffendingAge() {
        ExcursionCommercials com = commercials(PaxRange.defaultRange(), new ChildAdmission(true, 3));

        BookingQuotationException.ChildrenNotAdmitted refused =
                (BookingQuotationException.ChildrenNotAdmitted) org.assertj.core.api.Assertions.catchThrowable(
                        () -> com.bookingQuote(request(new Party(1, List.of(1, 5))), TestTime.NOW));

        assertThat(refused).isNotNull();
        assertThat(refused.ages()).containsExactly(1); // the 5-year-old is fine, the 1-year-old is not
        assertThat(refused.minAge()).isEqualTo(3);
    }

    @Test
    void aChildAtTheMinimumAgeIsAdmitted() {
        ExcursionCommercials com = commercials(PaxRange.defaultRange(), new ChildAdmission(true, 3));

        assertThatCode(() -> com.bookingQuote(request(new Party(1, List.of(3))), TestTime.NOW))
                .doesNotThrowAnyException();
    }

    @Test
    void theDefaultGatesRefuseNothing() {
        ExcursionCommercials com = commercials(PaxRange.defaultRange(), ChildAdmission.defaultAdmission());

        assertThatCode(() -> com.bookingQuote(request(new Party(4, List.of(0, 9))), TestTime.NOW))
                .doesNotThrowAnyException();
    }
}
