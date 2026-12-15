package com.example.demo.fulfilment.internal.queries.customer;

import com.example.demo.shared.domain.i18n.Translated;
import com.fasterxml.jackson.annotation.JsonInclude;
import com.fasterxml.jackson.annotation.JsonSubTypes;
import com.fasterxml.jackson.annotation.JsonTypeInfo;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.List;
import java.util.UUID;

/**
 * One booking as a list card — the shape behind {@code GET /api/customer/fulfilment/bookings}. The same
 * {@code serviceType} discriminator and the same vocabulary as {@link BookingView} (its {@code Status},
 * {@code MoneyView}, {@code PartyView} …), deliberately smaller: a card says what was booked, when it runs,
 * where it stands and what it cost — everything else (itinerary, answers, refund ladders, per-service actions)
 * is the detail's business, one click away.
 *
 * <p>The same customer-truth rules apply: a no-show reads {@code CONFIRMED}, and nothing operational or
 * cost-side ever appears.
 */
@JsonTypeInfo(use = JsonTypeInfo.Id.NAME, property = "serviceType")
@JsonSubTypes({
    @JsonSubTypes.Type(value = BookingSummaryView.ExcursionBookingSummaryView.class, name = "EXCURSION"),
    @JsonSubTypes.Type(value = BookingSummaryView.TransferBookingSummaryView.class, name = "TRANSFER")
})
public sealed interface BookingSummaryView
        permits BookingSummaryView.ExcursionBookingSummaryView, BookingSummaryView.TransferBookingSummaryView {

    /** The {@code BKG-} reference — also the card's link to its detail. */
    String reference();

    /** The customer's truth about where the booking stands. */
    BookingView.Status status();

    /** When it was booked. */
    Instant bookedAt();

    /** What was paid. */
    BookingView.MoneyView paid();

    /** An excursion card: the frozen title and picture, when it runs, who goes, and where to be. */
    @JsonInclude(JsonInclude.Include.NON_NULL)
    record ExcursionBookingSummaryView(
            String reference,
            BookingView.Status status,
            Instant bookedAt,
            BookingView.MoneyView paid,

            /** The excursion as sold — enough for the card. */
            Translated<String> title,
            UUID coverImageId,
            Translated<String> city,

            /** When it runs. */
            LocalDate date,
            String timeSlot,

            BookingView.PartyView party,

            /** Whether a pickup is included and still standing. */
            boolean pickupIncluded,

            /**
             * The standing pickup, card-sized: the hotel and — once announced — the time. Null when no pickup
             * was bought (or it was cancelled); then {@code meetingPoint} says where to go instead.
             */
            PickupSummaryView pickup,

            /** Where to be when there is no standing pickup. Null when the snapshot froze none. */
            BookingView.MeetingPointView meetingPoint,

            /**
             * When it was called off and why — null while it stands. The card leads with this instead of the
             * meeting point: directions to a trip that will not run are worse than no directions at all.
             */
            BookingView.CancelledView cancelled,

            /**
             * What came back, in the currency they were charged. Null when nothing did — including on a
             * booking that still stands. {@link #paid} remains the original charge, so the card can say
             * "201.25 of 402.50 refunded" without a second request; the two together are the only honest way
             * to show a partial refund, which one figure alone cannot express.
             */
            BookingView.MoneyView refunded) implements BookingSummaryView {
    }

    /** The pickup on a card: where from, and when — {@code time} null until it is announced. */
    @JsonInclude(JsonInclude.Include.NON_NULL)
    record PickupSummaryView(Translated<String> location, LocalTime time, boolean timeAnnounced) {
    }

    /** A transfer card: the journey shape and each ride's route in one line. */
    @JsonInclude(JsonInclude.Include.NON_NULL)
    record TransferBookingSummaryView(
            String reference,
            BookingView.Status status,
            Instant bookedAt,
            BookingView.MoneyView paid,

            BookingView.TransferKind kind,
            BookingView.PartyView party,
            List<RideSummaryView> rides) implements BookingSummaryView {
    }

    /**
     * One ride, card-compact: where from, where to, when — and where it stands. {@code legIndex} is the
     * ride's position in the booking's append-only ride list — the same index the review module keys a
     * transfer-leg review on, so the card can match a completed ride to its review.
     */
    @JsonInclude(JsonInclude.Include.NON_NULL)
    record RideSummaryView(
            int legIndex,
            BookingView.RideDirection direction,
            LocalDate date,
            LocalTime pickupTime,
            Translated<String> from,
            Translated<String> to,
            String vehicleCategory,
            BookingView.Status status) {
    }
}
