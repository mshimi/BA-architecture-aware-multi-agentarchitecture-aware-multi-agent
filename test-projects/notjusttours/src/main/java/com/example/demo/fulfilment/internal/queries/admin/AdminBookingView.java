package com.example.demo.fulfilment.internal.queries.admin;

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

/**
 * One booking as the OFFICE sees it — the contract behind
 * {@code GET /api/admin/fulfilment/bookings/{reference}}. Polymorphic on what was booked, tagged by
 * {@code serviceType}, like the customer view — and deliberately its opposite in what it carries: both
 * axes with their full stamps (who moved what, when, and the note), both sides of the money including
 * every history entry, the supplier conversation, the cancellation and no-show records with all four
 * figures, the provenance. Nothing is masked — a no-show reads NO_SHOW here.
 *
 * <p>Statuses travel as the domain enums' NAMES (strings on the wire); the frontend owns presentation.
 * Money is always explicit about its currency, because one transfer booking legally spans several.
 * The customer's display name is NOT here — the admin frontend joins {@code /api/admin/customers/{id}}
 * lazily off {@code ownerId}, so this module never reaches into another's read side for it. Supplier
 * names ARE here: ops reads boards by company name, and the supplier gateway resolves them per page.
 */
@JsonTypeInfo(use = JsonTypeInfo.Id.NAME, property = "serviceType")
@JsonSubTypes({
    @JsonSubTypes.Type(value = AdminBookingView.ExcursionAdminBookingView.class, name = "EXCURSION"),
    @JsonSubTypes.Type(value = AdminBookingView.TransferAdminBookingView.class, name = "TRANSFER")
})
public sealed interface AdminBookingView
        permits AdminBookingView.ExcursionAdminBookingView, AdminBookingView.TransferAdminBookingView {

    String reference();

    UUID bookingId();

    /** The customer — the admin frontend joins the profile lazily off this id. */
    UUID ownerId();

    /** Whether the purchase still exists — {@code LIVE} / {@code CANCELLED}. */
    String agreementStatus();

    /** How the work stands — {@code OPEN} / {@code CLOSED} / {@code BLOCKED}, with the full stamp. */
    StampView workState();

    /** Whether operational changes would be accepted right now — the write side's gate, pre-asked. */
    boolean operationalChangesAllowed();

    /** What keeps this booking open — empty when it may close. */
    ClosureView closure();

    /** The whole money side of the booking. */
    BookingMoneyView money();

    OrderRefView order();

    Instant createdAt();

    Instant updatedAt();

    // ── shared shapes ───────────────────────────────────────────────────────────────────────

    /** An amount in a named currency — money is never implied by context. */
    record MoneyView(BigDecimal amount, String currency) {
    }

    /** A sales figure: the gross, and what of it actually reaches the company account. */
    record SalesView(MoneyView gross, BigDecimal net, BigDecimal netEur) {
    }

    /** A state plus the circumstances of reaching it. */
    record StampView(String status, Instant at, String note, UUID by) {
    }

    /** Whether the booking may close, and what stands in the way, service by service. */
    record ClosureView(boolean closable, List<ClosureItemView> unfinished) {
    }

    /** One unmet closure requirement on one service. */
    record ClosureItemView(UUID serviceId, String requirement) {
    }

    /** The order identity this booking was minted from. */
    record OrderRefView(UUID orderId, String orderReference, UUID orderItemId) {
    }

    /** The booking's totals, their histories, and what actually passed with the customer. */
    record BookingMoneyView(
            SalesView totalSales,
            MoneyView totalCost,

            /** How much was settled with store credit — zero on a wholly card-paid booking. */
            MoneyView creditPaid,

            /** Every figure the sales total has been, oldest first. */
            List<MoneyChangeView> salesHistory,

            /** Every figure the cost total has been, oldest first. */
            List<MoneyChangeView> costHistory,

            /** What actually passed between us and the customer — charges and refunds. */
            List<PaymentView> payments) {
    }

    /** One history entry — the figure as it stood after the change, and who moved it why. */
    record MoneyChangeView(MoneyView figure, String note, Instant at, UUID by) {
    }

    /** One money movement with the customer. */
    record PaymentView(String kind, MoneyView amount, String status, String paymentId, String scope) {
    }

    /** How a service came to be — first purchase or a change of another. */
    record OriginView(String kind, String reason, UUID replaces, Instant createdAt, UUID createdBy,
            String createdByRole) {
    }

    /** The travel document, with the facts the customer view hides. */

    /**
     * The cancellation that happened — all four figures, both notes, the tier (null for a special
     * condition) and who bears the refund. {@code null} on a service that stands.
     */
    record CancellationRecordView(
            Instant at,
            UUID by,
            String byRole,
            String reason,
            String note,
            String supplierNote,
            UUID tierId,
            boolean refundBorneBySupplier,
            MoneyView keptSales,
            MoneyView refundedSales,
            MoneyView owedCost,
            MoneyView releasedCost) {
    }

    /** The no-show settlement — a service that RAN and was not taken. {@code null} while nobody said so. */
    record NoShowRecordView(
            Instant at,
            UUID by,
            String byRole,
            String note,
            MoneyView keptSales,
            MoneyView refundedSales,
            MoneyView owedCost,
            MoneyView releasedCost) {
    }

    /** The frozen ladder, plus where it stands right now — what a BY_POLICY cancel would do today. */
    record PolicyView(UUID policyId, String name, List<PolicyTierView> tiers, Integer refundPercentNow) {
    }

    /** One rung: this share back until this moment. */
    record PolicyTierView(UUID id, int refundPercent, LocalDateTime until, Integer hoursBeforeDeparture) {
    }

    /** Who is travelling. */
    record PartyView(int adults, List<Integer> childAges) {
    }

    /** A place, frozen as it read when sold. */
    record PlaceView(Translated<String> name, String type) {
    }

    /** Where the customer is told to be — the excursion's movable meeting point. */
    record MeetingPointView(Translated<String> description, String address) {
    }

    /** One frozen question with its answers — same vocabulary as the customer view, unfiltered. */
    record FieldView(String code, Translated<String> label, String type, List<String> options,
            boolean required, String scope, List<AnswerView> answers) {
    }

    /** One answer to one question. */
    record AnswerView(int participantIndex, String value) {
    }

    /** The vehicle promised, frozen at sale. */
    record VehicleView(String category, String make, String model, Integer maxPax, UUID imageId) {
    }

    /** The flight a ride is timed around — {@code null} when none is involved. */
    record FlightView(String kind, String flightNumber, String airport, LocalDateTime moment) {
    }

    // ── the excursion kind ──────────────────────────────────────────────────────────────────

    @JsonInclude(JsonInclude.Include.NON_NULL)
    record ExcursionAdminBookingView(
            String reference,
            UUID bookingId,
            UUID ownerId,
            String agreementStatus,
            StampView workState,
            boolean operationalChangesAllowed,
            ClosureView closure,
            BookingMoneyView money,
            OrderRefView order,
            Instant createdAt,
            Instant updatedAt,
            TripAdminView trip) implements AdminBookingView {
    }

    /** The one trip — everything ops can touch on it, with its full record. */
    @JsonInclude(JsonInclude.Include.NON_NULL)
    record TripAdminView(
            UUID tripId,
            UUID excursionId,
            String slug,
            Translated<String> title,
            String excursionKind,
            UUID supplierId,
            String supplierName,
            LocalDate date,
            String timeSlot,
            LocalDateTime departureAt,
            PartyView party,
            MeetingPointView meetingPoint,
            OriginView origin,
            StampView customerState,
            StampView supplierState,
            PickupAdminView pickup,
            TripMoneyView money,
            PolicyView cancellationPolicy,
            CancellationRecordView cancellation,
            NoShowRecordView noShow,
            List<FieldView> bookingFields) {
    }

    /** The trip's money: standing totals, the sold-at fixed points, and the excursion-only split. */
    record TripMoneyView(
            SalesView totalSales,
            MoneyView totalCost,
            SalesView originalSales,
            MoneyView originalCost,
            SalesView tripOnlySales,
            MoneyView tripOnlyCost) {
    }

    /** The pickup that brings them there — with its own money and its own record. */
    @JsonInclude(JsonInclude.Include.NON_NULL)
    record PickupAdminView(
            UUID pickupId,
            Translated<String> location,
            String locationType,
            LocalTime time,
            StampView timeState,
            SalesView sales,
            MoneyView cost,
            CancellationRecordView cancellation) {
    }

    // ── the transfer kind ───────────────────────────────────────────────────────────────────

    @JsonInclude(JsonInclude.Include.NON_NULL)
    record TransferAdminBookingView(
            String reference,
            UUID bookingId,
            UUID ownerId,
            String agreementStatus,
            StampView workState,
            boolean operationalChangesAllowed,
            ClosureView closure,
            BookingMoneyView money,
            OrderRefView order,
            Instant createdAt,
            Instant updatedAt,
            List<RideAdminView> rides) implements AdminBookingView {
    }

    /** One drive — its logistics, both conversations, its money and its records. */
    @JsonInclude(JsonInclude.Include.NON_NULL)
    record RideAdminView(
            UUID rideId,
            String direction,
            LocalDate date,
            LocalTime pickupTime,
            StampView pickupTimeState,

            /** The drive's own moment — collection time, or the flight it meets; outcome gates key on it. */
            LocalDateTime serviceMoment,
            PlaceView from,
            PlaceView to,
            VehicleView vehicle,
            FlightView flight,
            String roomNumber,
            Integer releaseHours,
            UUID supplierId,
            String supplierName,
            UUID routeId,
            PartyView party,
            OriginView origin,
            StampView customerState,
            StampView supplierState,
            SalesView sales,
            MoneyView cost,
            PolicyView cancellationPolicy,
            CancellationRecordView cancellation,
            NoShowRecordView noShow,
            List<FieldView> bookingFields) {
    }
}
