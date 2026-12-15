package com.example.demo.catalog.internal.domain.commercials;

import com.example.demo.catalog.internal.domain.commercials.pricing.Party;
import com.example.demo.catalog.internal.domain.excursion.ExcursionType;
import com.example.demo.catalog.internal.domain.excursion.cancellation.CancellationPolicy;
import com.example.demo.catalog.internal.domain.excursion.children.ChildAgeBand;
import com.example.demo.catalog.internal.domain.excursion.children.ChildrenPolicy;
import com.example.demo.catalog.internal.domain.excursion.transfer.TransferRequirement;
import com.example.demo.shared.domain.money.Currency;
import com.example.demo.shared.domain.money.Money;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

/**
 * The fully-resolved result of pricing one booking — every detail the booking flow needs, in one shape. Assembled
 * by the booking-quote service from the commercials {@link DeparturePricing} plus the excursion's policies, when
 * the departure is bookable and priceable.
 *
 * <p><strong>Amounts are supplier NET.</strong> The platform markup (from the {@code markup} module) and the
 * offer discount are applied by a higher layer; this quote <em>resolves</em> the best applicable offer and carries
 * its {@link #offerId()} plus how much it would save ({@link #offerSaving()}) but does not subtract it from
 * {@link #net()} — the NET is left whole so a caller can present the saving without the NET itself moving.
 *
 * <p>Carries the resolution ids ({@link #scheduleId()}, {@link #priceRuleId()}, {@link #offerId()}) plus the
 * excursion-level policies needed to book: the {@link #excursionType()}, the {@link #transferRequirement()} and
 * the resolved {@link #transfer()} pricing for the requested pickup area, the applicable {@link #childrenPolicy()}
 * (when the party has children), and the {@link #cancellationPolicy()}. Nullable fields are absent when they do
 * not apply (no offer, no transfer, no children, no cancellation policy set).
 *
 * @param excursionId         the excursion being booked
 * @param supplierId          the owning supplier — the scope for resolving the platform markup
 * @param excursionType       SHARED (per-person, child bands apply) or PRIVATE (group flat bracket)
 * @param currency            the currency all amounts share
 * @param departureDate       the departure date priced
 * @param bookingDate         the booking date (checked against the booking windows)
 * @param startTime           the canonical "HH:mm" slot priced
 * @param party               the party priced
 * @param scheduleId          the schedule that produces this departure
 * @param seats               bookable base capacity at this departure (bookings not yet subtracted)
 * @param priceRuleId         the price rule that priced the party
 * @param adultNet            per-adult NET (SHARED); {@code null} for PRIVATE (whole party priced in {@link #net})
 * @param childFares          per-child NET lines (SHARED only; empty otherwise)
 * @param net                 total party NET, excluding any transfer surcharge
 * @param offerId             the best applicable offer (discount applied above), or {@code null} when none applies
 * @param offerSaving         how much that offer would take off the price, or {@code null} when no offer applies
 * @param transferRequirement whether a transfer is required / optional / unavailable
 * @param transfer            the resolved transfer pricing for the requested pickup area, or {@code null} when no
 *                            pickup area was requested (see {@link Transfer} for the not-covered case)
 * @param childrenPolicy      the applicable children policy when the party has children, or {@code null}
 * @param cancellationPolicy  the excursion's cancellation policy, or {@code null} when none is set
 */
public record BookingQuote(
        UUID excursionId,
        UUID supplierId,
        ExcursionType excursionType,
        Currency currency,
        LocalDate departureDate,
        LocalDate bookingDate,
        String startTime,
        Party party,
        UUID scheduleId,
        int seats,
        UUID priceRuleId,
        Money adultNet,
        List<ChildFare> childFares,
        Money net,
        UUID offerId,
        Money offerSaving,
        TransferRequirement transferRequirement,
        com.example.demo.catalog.internal.domain.excursion.confirmation.ConfirmationMode confirmationMode,
        Transfer transfer,
        ChildrenPolicy childrenPolicy,
        CancellationPolicy cancellationPolicy,
        /**
         * The zone {@code departureDate} + {@code startTime} are wall time in — the excursion's effective zone.
         * Carried on the quote so the cart freezes it with the price rather than re-deriving it later against an
         * excursion that may since have moved city or gained an override.
         */
        java.time.ZoneId zone) {

    /** One child's resolved NET: their age, the age band that applied, and the price they pay (SHARED only). */
    public record ChildFare(int age, ChildAgeBand band, Money net) {}

    /**
     * The transfer (hotel pickup) resolution + pricing for the requested pickup area. Transfer is priced
     * per-person: each adult pays {@link #perPerson()} and each child pays a share of it set by the transfer
     * {@link #childrenPolicy()} band (or the full amount when their age is uncovered). The surcharge is separate
     * from the excursion {@link BookingQuote#net()}; a caller adds {@link #total()} on top.
     *
     * <p>When the requested area is not covered by the excursion, {@link #available()} is {@code false} and no
     * prices are set — the quote still succeeds so the caller can tell the guest transfer is not offered there.
     *
     * @param areaId         the requested pickup area
     * @param available      whether the area is covered (and therefore priced)
     * @param perPerson      the per-adult transfer surcharge, or {@code null} when not available
     * @param childFares     per-child transfer surcharges, or empty when not available / no children
     * @param total          the whole-party transfer surcharge, or {@code null} when not available
     * @param childrenPolicy the transfer children policy applied, or {@code null} when none / not available
     */
    public record Transfer(
            UUID areaId,
            boolean available,
            Money perPerson,
            List<ChildFare> childFares,
            Money total,
            ChildrenPolicy childrenPolicy,
            int pickupEarliestMinutes,
            int pickupLatestMinutes) {

        public Transfer {
            childFares = childFares == null ? List.of() : List.copyOf(childFares);
        }

        /** The requested area is not covered by the excursion — no transfer price is available. */
        public static Transfer unavailable(UUID areaId) {
            return new Transfer(areaId, false, null, List.of(), null, null, 0, 0);
        }

        /** The resolved, priced transfer for a covered area, with its pickup window (minutes before start). */
        public static Transfer priced(UUID areaId, Money perPerson, List<ChildFare> childFares, Money total,
                ChildrenPolicy childrenPolicy, int pickupEarliestMinutes, int pickupLatestMinutes) {
            return new Transfer(areaId, true, perPerson, childFares, total, childrenPolicy,
                    pickupEarliestMinutes, pickupLatestMinutes);
        }
    }
}
