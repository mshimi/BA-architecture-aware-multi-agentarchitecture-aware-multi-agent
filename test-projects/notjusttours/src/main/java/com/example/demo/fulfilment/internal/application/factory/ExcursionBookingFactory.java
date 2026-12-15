package com.example.demo.fulfilment.internal.application.factory;

import com.example.demo.cart.ExcursionBreakdown;
import com.example.demo.cart.PaidOrder;
import com.example.demo.fulfilment.FulfilmentEvent;
import com.example.demo.fulfilment.internal.domain.agreement.AgreementStatus;
import com.example.demo.fulfilment.internal.domain.agreement.BookingReference;
import com.example.demo.fulfilment.internal.domain.agreement.BookingState;
import com.example.demo.fulfilment.internal.domain.agreement.Payment;
import com.example.demo.fulfilment.internal.domain.agreement.PaymentState;
import com.example.demo.fulfilment.internal.domain.cancellation.ActorRole;
import com.example.demo.fulfilment.internal.domain.money.Cost;
import com.example.demo.fulfilment.internal.domain.money.CreditFunding;
import com.example.demo.fulfilment.internal.domain.money.CostChange;
import com.example.demo.fulfilment.internal.domain.lifecycle.CustomerState;
import com.example.demo.fulfilment.internal.domain.service.PickupTime;
import com.example.demo.fulfilment.internal.domain.service.Origin;
import com.example.demo.fulfilment.internal.domain.money.Sales;
import com.example.demo.fulfilment.internal.domain.money.SalesChange;
import com.example.demo.fulfilment.internal.domain.lifecycle.SupplierState;
import com.example.demo.fulfilment.internal.domain.money.TransferBreakdown;
import com.example.demo.fulfilment.internal.domain.excursion.ExcursionBooking;
import com.example.demo.fulfilment.internal.domain.excursion.ExcursionRef;
import com.example.demo.fulfilment.internal.domain.excursion.ExcursionSnapshot;
import com.example.demo.fulfilment.internal.domain.excursion.Schedule;
import com.example.demo.fulfilment.internal.domain.excursion.MeetingPoint;
import com.example.demo.fulfilment.internal.domain.excursion.Pickup;
import com.example.demo.fulfilment.internal.domain.excursion.Trip;
import com.example.demo.fulfilment.internal.domain.excursion.TripBreakdown;
import com.example.demo.shared.domain.Ids;
import com.example.demo.shared.domain.money.Money;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.format.DateTimeParseException;
import java.util.List;
import java.util.UUID;

/**
 * Mints an {@link ExcursionBooking} from a paid order's excursion line: the booking {@code OPEN}, one
 * {@code ORIGINAL} trip the customer already holds ({@code CONFIRMED} — paying is agreeing), the supplier not
 * yet told ({@code DRAFT}), the voucher owed, and one settled {@code CHARGE} for the line's share of the payment.
 *
 * <p>The display snapshot ({@code ExcursionSnapshot}) is not on the {@link PaidOrder} — the use case assembles
 * it from the live catalog and hands it in; null when the excursion is no longer live at minting time, in which
 * case reads degrade to the frozen reference.
 */
public final class ExcursionBookingFactory {

    private ExcursionBookingFactory() {
    }

    public static ExcursionBooking mint(PaidOrder order, PaidOrder.ExcursionItem item, ExcursionSnapshot snapshot,
            BookingReference reference, Instant now, java.math.BigDecimal eurRate) {
        ExcursionBreakdown breakdown = item.breakdown();
        Money excursionSales = breakdown.excursionFinal();
        Money excursionCost = excursionCost(breakdown);
        UUID tripId = Ids.newId();

        // Sales is what the customer pays, so the trip and its pickup each carry their share of the ACTUAL
        // charge, in the currency it was made in — apportioned by the figures they were quoted at, which stay
        // on as the frozen breakdowns. Without this the parts read in the pricing currency while the whole
        // reads in the charge currency, and every later subtraction silently mixes the two.
        com.example.demo.cart.MarkedUpPrice pickupPrice = item.breakdown().transfer();
        java.util.List<Money> quoted = java.util.Arrays.asList(excursionSales,
                pickupPrice == null ? null : pickupPrice.sales());
        Money[] chargeShares = ChargeShares.split(item.sales(), quoted);
        Money[] netShares = ChargeShares.split(item.netSales(), quoted);

        // The trip's money as sold. originalSales/originalCost are write-once (updatable = false), so this
        // is the only moment they can be set; totalSales/totalCost start as the same figures and move from
        // here — cancelling the pickup sheds its share from them.
        Sales soldSales = Sales.of(item.sales().currency(), item.sales().amount(), item.netSales().amount(),
                ChargeShares.toEur(item.netSales().amount(), eurRate));
        Cost soldCost = Cost.of(breakdown.costTotal().currency(), breakdown.costTotal().amount());

        Trip trip = Trip.builder()
                .id(tripId)
                .excursionRef(ExcursionRef.of(item.excursionId(), item.excursionSlug(), item.supplierId()))
                .excursionSnapshot(snapshot)
                // The trip's own copy starts as what they were shown, and is free to move afterwards.
                .meetingPoint(snapshot == null ? null
                        : MeetingPoint.of(snapshot.meetingPointDescription(), snapshot.meetingPointAddress()))
                // Denormalized off the snapshot so ops can filter whole lists by it without reading JSON.
                .excursionKind(snapshot == null ? null : snapshot.kind())
                .origin(Origin.of(Origin.Kind.ORIGINAL, null, null, now, null, ActorRole.SYSTEM))
                .customerState(CustomerState.of(CustomerState.Status.CONFIRMED, now, null, null))
                // ON-REQUEST: a supplier-confirmed request is born ACCEPTED — the conversation already
                // happened before the money moved (an initial value at mint, not a transition; the state
                // machine stays untouched). Every instant purchase starts DRAFT as always.
                .supplierState(item.supplierAcceptedAt() != null
                        ? SupplierState.of(SupplierState.Status.ACCEPTED, item.supplierAcceptedAt(), null, null)
                        : SupplierState.of(SupplierState.Status.DRAFT, now, null, null))
                .orderId(order.orderId())
                .orderItemId(item.itemId())
                .schedule(Schedule.of(item.departureDate(), item.timeSlot(),
                        resolveDeparture(item.departureDate(), item.timeSlot()), item.zoneId()))
                .party(SnapshotMapping.party(item.party()))
                .cancellationPolicy(SnapshotMapping.policy(item.cancellationPolicy(),
                        serviceMoment(item.departureDate(), item.timeSlot())))
                .originalSales(soldSales)
                .originalCost(soldCost)
                .totalSales(soldSales.copy())
                .totalCost(soldCost.copy())
                .tripSales(chargeShares[0] == null ? null : Sales.of(chargeShares[0].currency(),
                        chargeShares[0].amount(), netShares[0] == null ? null : netShares[0].amount(),
                        netShares[0] == null ? null : ChargeShares.toEur(netShares[0].amount(), eurRate)))
                .tripCost(Cost.of(excursionCost.currency(), excursionCost.amount()))
                .tripBreakdown(tripBreakdown(breakdown))
                .bookingFields(SnapshotMapping.fields(item.bookingFields()))
                .pickup(pickup(item, chargeShares[1], netShares[1], eurRate, now))
                .build();

        Sales totalSales = soldSales.copy();
        Cost totalCost = Cost.of(breakdown.costTotal().currency(), breakdown.costTotal().amount());

        ExcursionBooking booking = ExcursionBooking.builder()
                .id(Ids.newId())
                .reference(reference)
                .ownerId(order.ownerId())
                .agreementStatus(AgreementStatus.LIVE)
                .state(BookingState.of(BookingState.Status.OPEN, now, null, null))
                .totalSales(totalSales)
                .totalCost(totalCost)
                .orderId(order.orderId())
                .orderReference(order.reference())
                .orderItemId(item.itemId())
                .creditFunding(CreditFunding.of(item.sales(), item.creditApplied()))
                .salesHistory(List.of(SalesChange.of(totalSales, "initial", now, null)))
                .costHistory(List.of(CostChange.of(totalCost, "initial", now, null)))
                .payments(List.of(Payment.of(Payment.Kind.CHARGE, item.sales(), order.paymentIntentRef(),
                        order.items().size() > 1 ? Payment.Scope.MULTI_BOOKING : Payment.Scope.SINGLE_BOOKING,
                        PaymentState.of(PaymentState.Status.SETTLED, now, null, null))))
                .createdAt(now)
                .updatedAt(now)
                .trip(trip)
                .build();
        booking.announceCreated(order.orderId(), booking.kind().name(), item.sales(), item.netSales(),
                item.creditApplied(),
                order.paymentIntentRef(), List.of(new FulfilmentEvent.CostLine(tripId,
                        item.supplierId(), breakdown.costTotal())));
        // The capacity fact beside the money fact: which departure, how many seats (every traveller one).
        booking.announceTripBooked(tripId, item.excursionId(), item.departureDate(), item.timeSlot(),
                item.party().adults(), item.party().children().size(), item.itemId(), now);
        return booking;
    }

    /** The excursion-only cost side: the pax lines' cost less the offer's cost share. */
    private static Money excursionCost(ExcursionBreakdown breakdown) {
        Money cost = breakdown.excursion().cost();
        return breakdown.offer() == null ? cost : cost.subtract(breakdown.offer().cost());
    }

    private static TripBreakdown tripBreakdown(ExcursionBreakdown breakdown) {
        List<TripBreakdown.PaxLine> lines = breakdown.pax().stream()
                .map(pax -> TripBreakdown.PaxLine.of(TripBreakdown.PaxType.valueOf(pax.type().name()), pax.age(),
                        SnapshotMapping.price(pax.price())))
                .toList();
        return TripBreakdown.of(lines, SnapshotMapping.price(breakdown.offer()), breakdown.excursionFinal());
    }

    /** The trip's pickup, when one was bought — {@code null} when the customer makes their own way. */
    private static Pickup pickup(PaidOrder.ExcursionItem item, Money charged, Money chargedNet,
            java.math.BigDecimal eurRate, Instant now) {
        com.example.demo.cart.MarkedUpPrice price = item.breakdown().transfer();
        if (item.pickup() == null && price == null) {
            return null;
        }
        return Pickup.builder()
                .location(SnapshotMapping.place(item.pickup()))
                .pickupTimeState(PickupTime.pending(now))
                // Sales in the charge currency (the pickup's share of what was paid); cost in the supplier's own.
                .sales(charged == null ? null : Sales.of(charged.currency(), charged.amount(),
                        chargedNet == null ? null : chargedNet.amount(),
                        chargedNet == null ? null : ChargeShares.toEur(chargedNet.amount(), eurRate)))
                .cost(price == null ? null : Cost.of(price.cost().currency(), price.cost().amount()))
                .breakdown(price == null ? null : TransferBreakdown.of(SnapshotMapping.price(price)))
                .build();
    }

    /**
     * The moment the trip was sold to happen at — what the cancellation deadlines are resolved against. The
     * resolved departure where the slot parses; otherwise the day itself, so a policy still has something to
     * hang on rather than silently becoming non-refundable over an unparseable label.
     */
    private static LocalDateTime serviceMoment(java.time.LocalDate date, String timeSlot) {
        LocalDateTime departure = resolveDeparture(date, timeSlot);
        if (departure != null) {
            return departure;
        }
        return date == null ? null : date.atStartOfDay();
    }

    /** {@code date} at the slot's time when the slot parses as one ({@code "09:00"}); {@code null} otherwise. */
    private static LocalDateTime resolveDeparture(java.time.LocalDate date, String timeSlot) {
        if (date == null || timeSlot == null) {
            return null;
        }
        try {
            return date.atTime(LocalTime.parse(timeSlot.trim()));
        } catch (DateTimeParseException e) {
            return null;
        }
    }
}
