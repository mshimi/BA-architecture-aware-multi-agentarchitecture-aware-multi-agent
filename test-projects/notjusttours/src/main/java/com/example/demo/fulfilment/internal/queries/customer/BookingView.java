package com.example.demo.fulfilment.internal.queries.customer;

import com.example.demo.shared.domain.i18n.Translated;
import com.fasterxml.jackson.annotation.JsonInclude;
import com.fasterxml.jackson.annotation.JsonSubTypes;
import com.fasterxml.jackson.annotation.JsonTypeInfo;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.util.List;
import java.util.UUID;
import com.example.demo.fulfilment.internal.domain.cancellation.CancellationReason;

/**
 * One of the customer's bookings, shaped for the frontend — the contract behind
 * {@code GET /api/customer/fulfilment/bookings/{reference}}. Polymorphic on what was booked, tagged by
 * {@code serviceType} ({@code EXCURSION} / {@code TRANSFER}), both kinds sharing this parent.
 *
 * <p><strong>Frontend-oriented, not database-shaped.</strong> The page has four questions and this view answers
 * all of them without the client knowing anything about our internals:
 * <ol>
 *   <li><em>What did I book?</em> — the service as it was sold, from the frozen snapshots (title, itinerary,
 *       meeting point, places, vehicle), the schedule and the party.</li>
 *   <li><em>Where does it stand?</em> — {@link Status}: the customer's truth, not the operational one. A
 *       no-show is <strong>not</strong> a customer-facing state: the booking still reads {@code CONFIRMED}
 *       (only the actions close). Supplier acceptance, costs, margins and admin notes are never here.</li>
 *   <li><em>What did I pay, what comes back?</em> — {@link PaymentSummaryView}: the charge, and every refund
 *       with where it stands.</li>
 *   <li><em>What can I do right now?</em> — decided by the server, never recomputed by the client:
 *       {@link CancellationOptionView} (may I cancel, what would come back <em>now</em>, the frozen refund
 *       ladder resolved to concrete moments) and {@link AmendmentView} (may I still change my answers, until
 *       when).</li>
 * </ol>
 *
 * <p>Localized text ships as {@link Translated} maps — the client picks the visitor's language. Money is always
 * a {@link MoneyView} (amount + ISO currency), self-describing because one booking can legally involve more than
 * one currency (a ride settles in its company's currency). Deadlines that count down to a departure
 * ({@code until}, {@code freeCancellationUntil}) are {@link LocalDateTime} — local wall time at the destination,
 * the same basis the refund math itself uses.
 */
@JsonTypeInfo(use = JsonTypeInfo.Id.NAME, property = "serviceType")
@JsonSubTypes({
    @JsonSubTypes.Type(value = BookingView.ExcursionBookingView.class, name = "EXCURSION"),
    @JsonSubTypes.Type(value = BookingView.TransferBookingView.class, name = "TRANSFER")
})
public sealed interface BookingView
        permits BookingView.ExcursionBookingView, BookingView.TransferBookingView {

    /** The {@code BKG-} reference the booking is known by — also how every action route addresses it. */
    String reference();

    /** The customer's truth about where the booking stands. */
    Status status();

    /** When it was booked. */
    Instant bookedAt();

    /** What was paid and what is coming back. */
    PaymentSummaryView payment();

    /** Whether the whole booking can be cancelled now, and what that would mean. */
    CancellationOptionView cancellation();

    /**
     * The cancellation that HAPPENED — null while the booking stands. Until this existed a customer whose
     * trip we called off for a storm saw a booking that had simply vanished: the view carried the option to
     * cancel and no record of one.
     */
    CancelledView cancelled();

    /**
     * Where a booking (or one service of it) stands, as the customer is told it: {@code CONFIRMED} — it is
     * theirs and upcoming or simply not delivered otherwise; {@code COMPLETED} — it ran; {@code CANCELLED} —
     * called off. Deliberately nothing else: internal states that are not the customer's business (a no-show,
     * the supplier conversation) never surface here.
     */
    enum Status {
        CONFIRMED,
        COMPLETED,
        CANCELLED
    }

    /** An amount in a named currency — money is never implied by context. */
    record MoneyView(BigDecimal amount, String currency) {
    }

    /** The customer's money side: what they paid, and every refund with where it stands. */
    record PaymentSummaryView(

            /** What was charged for this booking. */
            MoneyView paid,

            /** Every refund owed or made, oldest first — empty when none. */
            List<RefundView> refunds) {
    }

    /**
     * One refund and — as importantly — HOW it comes back. The page used to promise every refund would reach
     * "the card you paid with within 5–10 business days"; refunds are issued as store credit, so that was
     * wrong on both the vehicle and the waiting.
     *
     * <p>Read from the frozen cancellation settlement records (the trip's, a standalone pickup's, each cancelled
     * ride's) — what those returned to the customer, oldest first — not from payment rows: no payment row is
     * written when store credit is granted. A processor refund row, should one ever be written, is money back
     * on the {@link RefundVehicle#CARD card}.
     */
    record RefundView(MoneyView amount, RefundStatus status, RefundVehicle vehicle) {
    }

    /** Where a refund stands: on its way, or arrived. */
    enum RefundStatus {
        IN_PROGRESS,
        PAID
    }

    /**
     * How a refund reaches the customer. {@link #STORE_CREDIT} is the only vehicle a cancellation uses today —
     * it grants spendable credit, and the customer can ask for it to be paid out from their credits page.
     * {@link #CARD} is a processor refund — the shape a payment refund row would describe, so the contract does
     * not have to change the day money-back-to-card ships.
     */
    enum RefundVehicle {
        STORE_CREDIT,
        CARD
    }

    /**
     * Whether cancelling is possible right now and what it would mean — fully decided by the server. The
     * client renders; it never computes: {@code allowed} is the button, {@code refundIfCancelledNow} is the
     * confirmation dialog's figure, and {@code terms} is the frozen refund ladder resolved against this
     * booking's own departure ("100% back until 30 Jul 09:00"). An empty {@code terms} on an allowed
     * cancellation means non-refundable: cancelling returns nothing.
     */
    @JsonInclude(JsonInclude.Include.NON_NULL)
    record CancellationOptionView(

            /** Whether the cancel action should be offered at all. */
            boolean allowed,

            /** Until when cancelling returns everything — null when it never does. */
            LocalDateTime freeCancellationUntil,

            /** What would come back if cancelled at this moment — null when {@code allowed} is false. */
            RefundPreviewView refundIfCancelledNow,

            /** The frozen ladder, resolved to concrete moments, most generous first. */
            List<RefundTierView> terms) {
    }

    /**
     * What the customer is told about a cancellation that HAPPENED: when, why, and how the money settled. The
     * reason is sent as a NAME — the storefront owns the wording in each of its languages, and this module
     * never sends a sentence. The {@code settlement} is read off the frozen record, never recomputed from the
     * live policy, and is null when the record carries no figures (a booking cancelled before they were kept).
     *
     * <p>Deliberately not carried: who cancelled it (a customer has no use for our operator's id) and the
     * internal note, which is written for colleagues and reads badly to a stranger.
     */
    @JsonInclude(JsonInclude.Include.NON_NULL)
    record CancelledView(Instant at, CancellationReason reason, SettlementView settlement) {
    }

    /**
     * How the money settled when it was cancelled — the three figures a customer actually asks about, in the
     * currency they were charged in. {@code basis} is the figure the terms were applied to
     * ({@code fee + refunded}): the charge, unless something was cancelled or adjusted before this (a pickup
     * dropped earlier, say) — what was actually charged stays {@link PaymentSummaryView#paid()}. {@code fee} is
     * what was kept; {@code refunded} is what came back — the recorded zero when nothing did, so the triple
     * always adds up. {@code refundPercent} is the share of the frozen ladder that decided it — null when no
     * tier did (special terms, or no tier still open) or when several rides settled under different shares; the
     * money is the truth, the percent only a label. {@code vehicle} says how the refund reached the customer —
     * null when nothing came back.
     */
    @JsonInclude(JsonInclude.Include.NON_NULL)
    record SettlementView(MoneyView basis, MoneyView fee, MoneyView refunded, Integer refundPercent,
            RefundVehicle vehicle) {
    }

    /** Why it was called off — mirrors the domain enum; the storefront translates the name. */
    enum CancellationReason {
        WEATHER, SUPPLIER_CANCELLED, VEHICLE_OR_EQUIPMENT, TOO_FEW_TRAVELLERS, SAFETY_OR_AUTHORITY,
        SCHEDULE_CHANGED, OVERBOOKED, CUSTOMER_REQUEST, PAYMENT_PROBLEM, OTHER
    }


    /** One rung of the refund ladder: this share back, until this moment. */
    record RefundTierView(int refundPercent, LocalDateTime until) {
    }

    /**
     * The refund a cancellation at this moment would produce. {@code percent} is the tier share it comes from —
     * null when the figure aggregates services with different terms and no single share describes it.
     */
    record RefundPreviewView(MoneyView amount, Integer percent) {
    }

    /** Who is travelling. */
    record PartyView(int adults, List<Integer> childAges) {
    }


    // ── the checkout answers, and whether they may still change ─────────────────────────────────────

    /**
     * The checkout questions as they were frozen onto the booking, plus whether they may still be changed.
     *
     * <p>The <strong>whole question set</strong> is returned, answered or not — not just the answers. That is
     * what makes {@code PUT /details} usable by the customer: the amendment is <em>wholesale</em> (an omitted
     * required answer is a rejection, not "unchanged"), so a client can only build a valid body if it knows
     * every {@code code}, which are {@code required}, and what a {@code SELECT} may contain. Handing back only
     * the filled-in answers made the write endpoint unreachable from the read.
     *
     * <p>Deliberately the same shape the admin view uses ({@code AdminBookingView.FieldView}) — one vocabulary
     * for one concept. The grouping the client renders (once-per-trip questions together, then a block per
     * traveller) follows from {@link AnswerScope}, so it is derived rather than duplicated on the wire.
     */
    record TravellerDetailsView(List<FieldView> fields, AmendmentView amendment) {
    }

    /**
     * One frozen question: its stable {@code code} (the handle {@code PUT /details} answers by), the
     * per-language {@code label}, the input {@code type}, the {@code options} a {@code SELECT} allows, whether
     * it is {@code required}, its {@code scope}, and the answers given so far — empty when nobody answered yet.
     */
    record FieldView(String code, Translated<String> label, AnswerType type, List<String> options,
            boolean required, AnswerScope scope, List<AnswerView> answers) {
    }

    /**
     * One answer to one question. {@code participantIndex} is the traveller slot — adults first, then children
     * — and is always {@code 0} for a {@link AnswerScope#PER_TRIP} question, which has exactly one slot.
     */
    record AnswerView(int participantIndex, String value) {
    }

    /** Whether a question is asked once for the whole trip, or once of every traveller. */
    enum AnswerScope {
        PER_TRIP,
        PER_TRAVELLER
    }

    /** What sort of input a question took — a render hint, nothing more. */
    enum AnswerType {
        TEXT,
        EMAIL,
        TEL,
        DATE,
        TIME,
        DATETIME,
        SELECT
    }

    /**
     * Whether the answers may still be changed — {@code allowed} is the decided truth (policy, booking still
     * open, service still ahead, deadline not passed — all folded in), {@code until} the moment to count down
     * to (null when changing was never allowed).
     */
    record AmendmentView(boolean allowed, LocalDateTime until) {
    }

    // ── shared display shapes ───────────────────────────────────────────────────────────────────────

    /** A price line, as a fact: what was priced, the child's age when that matters, and the amount. */
    record PriceLineView(LineKind kind, Integer age, MoneyView amount) {
    }

    /** What a price line priced. {@code OFFER} lines are negative — the saving that came off. */
    enum LineKind {
        ADULT,
        CHILD,
        GROUP,
        PICKUP,
        OFFER
    }

    /** What sort of place a pickup or drop-off is. */
    enum PlaceKind {
        HOTEL,
        AIRPORT,
        PORT,
        RESTAURANT
    }

    // ── the excursion kind ──────────────────────────────────────────────────────────────────────────

    /** One excursion booking: the excursion as sold, when it runs, who goes, the pickup, and what can be done. */
    @JsonInclude(JsonInclude.Include.NON_NULL)
    record ExcursionBookingView(
            String reference,
            Status status,
            Instant bookedAt,
            PaymentSummaryView payment,

            /** The excursion as the customer saw it when they booked — frozen; catalog changes never reach it. */
            ExcursionView excursion,

            /** When it runs. */
            LocalDate date,
            String timeSlot,
            LocalDateTime departureAt,

            PartyView party,

            /** The pickup that brings them there — null when they make their own way. */
            PickupView pickup,

            /** The sales price, line by line; lines with {@code OFFER} negative. Empty when none was frozen. */
            List<PriceLineView> priceLines,

            /** The checkout answers and whether they may still change. */
            TravellerDetailsView details,

            CancellationOptionView cancellation,
            CancelledView cancelled) implements BookingView {
    }

    /** The excursion as sold — everything the page renders about the product, frozen at purchase. */
    record ExcursionView(

            /** For the client-side joins the view deliberately does not do: the review, the catalog page. */
            UUID excursionId,
            String slug,

            Translated<String> title,
            Translated<String> shortDescription,
            ExcursionKind kind,
            Integer durationMinutes,
            UUID coverImageId,
            Translated<String> city,
            Translated<String> country,
            List<ItineraryStepView> itinerary,
            MeetingPointView meetingPoint) {
    }

    /** How the excursion is run. */
    enum ExcursionKind {
        SHARED,
        PRIVATE
    }

    /** One step of the published itinerary, frozen as sold. */
    record ItineraryStepView(Translated<String> title, Translated<String> description) {
    }

    /** Where to meet, when there is no pickup — or alongside one. */
    record MeetingPointView(Translated<String> description, String address) {
    }

    /**
     * The excursion's pickup. {@code time} is null until it is announced ({@code timeAnnounced} false reads
     * "we will tell you the evening before"). {@code status CANCELLED} means only the pickup was cancelled —
     * the excursion stands and the customer makes their own way. Its own {@link CancellationOptionView}
     * because the pickup can be cancelled on its own, with its own money.
     */
    @JsonInclude(JsonInclude.Include.NON_NULL)
    record PickupView(
            PickupStatus status,
            Translated<String> location,
            PlaceKind locationType,
            LocalTime time,
            boolean timeAnnounced,
            MoneyView price,
            CancellationOptionView cancellation) {
    }

    /** Whether the pickup still stands. */
    enum PickupStatus {
        INCLUDED,
        CANCELLED
    }

    // ── the transfer kind ───────────────────────────────────────────────────────────────────────────

    /**
     * One transfer booking: each ride a full block of its own — its own places, vehicle, status and actions —
     * because a return can be cancelled while the outbound stands. The booking-level {@code cancellation}
     * covers cancelling everything at once.
     */
    @JsonInclude(JsonInclude.Include.NON_NULL)
    record TransferBookingView(
            String reference,
            Status status,
            Instant bookedAt,
            PaymentSummaryView payment,
            TransferKind kind,
            PartyView party,
            List<RideView> rides,
            CancellationOptionView cancellation,
            CancelledView cancelled) implements BookingView {
    }

    /** What shape of transfer was bought. */
    enum TransferKind {
        ONE_WAY,
        ROUND_TRIP
    }

    /**
     * One ride. {@code rideId} is deliberately public — it is how the cancel-one-ride action is addressed
     * ({@code POST …/cancellation/{rideId}}). {@code price} is the ride's own price in its company's currency;
     * what the customer actually paid is the booking-level {@link PaymentSummaryView}.
     */
    @JsonInclude(JsonInclude.Include.NON_NULL)
    record RideView(
            UUID rideId,
            Status status,
            RideDirection direction,
            LocalDate date,
            LocalTime pickupTime,
            PlaceView from,
            PlaceView to,
            VehicleView vehicle,
            FlightView flight,

            /**
             * The room the driver asks for — null unless the drive starts at a hotel. That, together with
             * {@code date} + {@code pickupTime}, is what {@code PUT …/hotel-details/{rideId}} patches.
             */
            String roomNumber,

            MoneyView price,
            TravellerDetailsView details,
            CancellationOptionView cancellation) {
    }

    /** Which half of a round trip a ride is — null on a one-way booking. */
    enum RideDirection {
        OUTBOUND,
        RETURN
    }

    /** A place, frozen as it read when sold. */
    record PlaceView(Translated<String> name, PlaceKind type) {
    }

    /** The vehicle promised, frozen at sale. */
    record VehicleView(String category, String make, String model, Integer maxPax, UUID imageId,
            FeaturesView features) {
    }

    /** What the vehicle offers. */
    record FeaturesView(boolean airConditioning, boolean wifi, boolean childSeat,
            boolean wheelchairAccessible) {
    }

    /**
     * The flight a ride is timed around — null when none is involved. {@code kind} says which half applies, so
     * the client renders (and submits) the right form: the other half is always null, because which end of the
     * drive is the airport decides which facts exist at all.
     */
    record FlightView(FlightKind kind, String flightNumber, String departureAirport, LocalDateTime arrivalTime,
            String destinationAirport, LocalDateTime takeoffTime) {
    }

    /** Which end of the drive the airport is — {@code ARRIVAL} lands them, {@code DEPARTURE} sends them off. */
    enum FlightKind {
        ARRIVAL,
        DEPARTURE
    }
}
