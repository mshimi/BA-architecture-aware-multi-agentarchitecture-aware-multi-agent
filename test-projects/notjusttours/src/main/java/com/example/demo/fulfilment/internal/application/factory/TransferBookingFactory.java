package com.example.demo.fulfilment.internal.application.factory;

import com.example.demo.cart.PaidOrder;
import com.example.demo.cart.TransferWay;
import com.example.demo.fulfilment.FulfilmentEvent;
import com.example.demo.fulfilment.internal.domain.service.PickupTime;
import com.example.demo.fulfilment.internal.domain.transfer.FlightDetails;
import com.example.demo.fulfilment.internal.domain.service.Place;
import com.example.demo.fulfilment.internal.domain.service.BookingFields;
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
import com.example.demo.fulfilment.internal.domain.service.Origin;
import com.example.demo.fulfilment.internal.domain.money.Sales;
import com.example.demo.fulfilment.internal.domain.money.SalesChange;
import com.example.demo.fulfilment.internal.domain.lifecycle.SupplierState;
import com.example.demo.fulfilment.internal.domain.money.TransferBreakdown;
import com.example.demo.fulfilment.internal.domain.transfer.Ride;
import com.example.demo.fulfilment.internal.domain.transfer.Rides;
import com.example.demo.fulfilment.internal.domain.transfer.RouteRef;
import com.example.demo.fulfilment.internal.domain.transfer.TransferBooking;
import com.example.demo.fulfilment.internal.domain.transfer.Vehicle;
import com.example.demo.shared.domain.Ids;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/**
 * Mints a {@link TransferBooking} from a paid order's transfer line: the booking {@code OPEN}, one
 * {@code ORIGINAL} ride per way — each already held by the customer ({@code CONFIRMED}), its driving company not
 * yet told ({@code DRAFT}), its pickup time {@code SCHEDULED} as chosen at booking — and one settled
 * {@code CHARGE} for the line's share of the payment.
 *
 * <p>Each ride's built-in logistics answers — the flight it is timed around, the room number, the wished hotel
 * pickup time — are lifted out of the frozen booking fields into their typed shapes as the ride is minted
 * ({@link TransferLogistics}), keyed by the ride's own index. The questions stay frozen exactly as answered; the
 * typed copy is what readers and the flight-change use case work on.
 */
public final class TransferBookingFactory {

    private TransferBookingFactory() {
    }

    public static TransferBooking mint(PaidOrder order, PaidOrder.TransferItem item, BookingReference reference,
            Instant now, java.math.BigDecimal eurRate) {
        // Sales is what the customer pays, so each ride carries its share of the ACTUAL charge, in the currency
        // they were charged in — apportioned by the rides' quoted prices, which stay on as the frozen breakdowns.
        List<com.example.demo.shared.domain.money.Money> quoted = item.ways().stream()
                .map(way -> wayPrice(item, way))
                .map(price -> price == null ? null : price.sales())
                .toList();
        com.example.demo.shared.domain.money.Money[] chargeShares = ChargeShares.split(item.sales(), quoted);
        com.example.demo.shared.domain.money.Money[] netShares = ChargeShares.split(item.netSales(), quoted);

        List<Ride> rides = new ArrayList<>();
        List<FulfilmentEvent.CostLine> costLines = new ArrayList<>();
        for (int legIndex = 0; legIndex < item.ways().size(); legIndex++) {
            TransferWay way = item.ways().get(legIndex);
            UUID rideId = Ids.newId();
            rides.add(ride(rideId, order, item, way, legIndex, chargeShares[legIndex], netShares[legIndex],
                    eurRate, now));
            com.example.demo.cart.MarkedUpPrice price = wayPrice(item, way);
            costLines.add(new FulfilmentEvent.CostLine(rideId, way.supplierId(),
                    price == null ? null : price.cost()));
        }

        Sales totalSales = Sales.of(item.sales().currency(), item.sales().amount(), item.netSales().amount(),
                ChargeShares.toEur(item.netSales().amount(), eurRate));
        Cost totalCost = Cost.of(item.breakdown().costTotal().currency(), item.breakdown().costTotal().amount());

        TransferBooking booking = TransferBooking.builder()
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
                .rides(Rides.of(rides))
                .build();
        booking.announceCreated(order.orderId(), booking.kind().name(), item.sales(), item.netSales(),
                item.creditApplied(),
                order.paymentIntentRef(), costLines);
        return booking;
    }

    private static Ride ride(UUID rideId, PaidOrder order, PaidOrder.TransferItem item, TransferWay way,
            int legIndex, com.example.demo.shared.domain.money.Money charged,
            com.example.demo.shared.domain.money.Money chargedNet, java.math.BigDecimal eurRate, Instant now) {
        com.example.demo.cart.MarkedUpPrice price = wayPrice(item, way);
        // The frozen questions carry this ride's logistics answers under transfer.leg{i}.* — the cart's own
        // field codes — read once, here.
        BookingFields fields =
                SnapshotMapping.fields(item.transferFields());
        Place from =
                SnapshotMapping.place(way.pickup());
        Place to =
                SnapshotMapping.place(way.dropoff());
        // Which end of this drive is the airport is what decides the flight's shape — the same rule the ride
        // re-derives whenever the flight is changed later.
        com.example.demo.fulfilment.internal.domain.transfer.FlightDetails.Kind flightKind =
                com.example.demo.fulfilment.internal.domain.transfer.FlightDetails.kindFor(
                        from == null ? null : from.type(), to == null ? null : to.type());
        java.time.LocalDateTime pickupAt = TransferLogistics.hotelPickupTime(fields, legIndex);
        return Ride.builder()
                .id(rideId)
                .routeRef(RouteRef.of(way.tripId(), way.supplierId()))
                .origin(Origin.of(Origin.Kind.ORIGINAL, null, null, now, null, ActorRole.SYSTEM))
                .customerState(CustomerState.of(CustomerState.Status.CONFIRMED, now, null, null))
                .supplierState(SupplierState.of(SupplierState.Status.DRAFT, now, null, null))
                .orderId(order.orderId())
                .orderItemId(item.itemId())
                .direction(direction(item, way))
                .from(from)
                .to(to)
                .date(pickupAt == null ? way.date() : pickupAt.toLocalDate())
                .zoneId(way.zoneId())
                // The customer chose their hotel collection moment at checkout, so that is the moment — what
                // they asked for is what is scheduled, day and time.
                //
                // An airport pickup has none: nobody is collected at a time chosen in advance when the thing
                // being met is a flight. The booked slot is what was priced, not when the driver comes, and
                // the landing time is an estimate — so the ride is minted with no collection time and ops
                // sets it once the flight is known.
                .pickupTime(flightKind == FlightDetails.Kind.ARRIVAL ? null
                        : pickupAt == null ? way.time() : pickupAt.toLocalTime())
                .pickupTimeState(PickupTime.scheduled(now))
                .releaseHours(way.releaseHours())
                .vehicle(vehicle(way.vehicle()))
                .party(SnapshotMapping.party(item.party()))
                // Resolved against the moment the drive was SOLD to happen at — the ride's own booked slot,
                // which exists even on an airport pickup whose collection time is not fixed yet. What ops
                // later settles that collection to cannot move a deadline the customer already spent.
                .cancellationPolicy(SnapshotMapping.policy(way.cancellation(), serviceMoment(way)))
                .bookingFields(fields)
                .flightDetails(TransferLogistics.flight(fields, legIndex, flightKind))
                .roomNumber(TransferLogistics.roomNumber(fields, legIndex))
                // Sales in the charge currency (this ride's share of what was paid); cost in the company's own.
                .sales(charged == null ? null : Sales.of(charged.currency(), charged.amount(),
                        chargedNet == null ? null : chargedNet.amount(),
                        chargedNet == null ? null : ChargeShares.toEur(chargedNet.amount(), eurRate)))
                .cost(price == null ? null : Cost.of(price.cost().currency(), price.cost().amount()))
                .breakdown(price == null ? null : TransferBreakdown.of(SnapshotMapping.price(price)))
                .build();
    }

    /**
     * The moment this ride was sold to happen at — the day and slot booked, or the day itself when no time was
     * fixed. Deliberately the <em>booked</em> slot rather than whatever the pickup is later settled to: the
     * cancellation deadlines hang on it, and they must not follow the collection time around.
     */
    private static java.time.LocalDateTime serviceMoment(TransferWay way) {
        if (way.date() == null) {
            return null;
        }
        return way.time() == null ? way.date().atStartOfDay() : way.date().atTime(way.time());
    }

    /** One-way rides carry no direction; a round trip's rides carry their half. */
    private static Ride.Direction direction(PaidOrder.TransferItem item, TransferWay way) {
        if (item.direction() != com.example.demo.cart.TransferBreakdown.Direction.ROUND_TRIP) {
            return null;
        }
        return way.leg() == com.example.demo.cart.TransferBreakdown.Leg.RETURN
                ? Ride.Direction.RETURN
                : Ride.Direction.OUTBOUND;
    }

    private static com.example.demo.cart.MarkedUpPrice wayPrice(PaidOrder.TransferItem item, TransferWay way) {
        return item.breakdown().ways().stream()
                .filter(wayPrice -> wayPrice.leg() == way.leg())
                .map(com.example.demo.cart.TransferBreakdown.WayPrice::price)
                .findFirst()
                .orElse(null);
    }

    private static Vehicle vehicle(TransferWay.Vehicle vehicle) {
        if (vehicle == null) {
            return null;
        }
        Vehicle.Features features = vehicle.features() == null ? null
                : Vehicle.Features.of(vehicle.features().airConditioning(), vehicle.features().wifi(),
                        vehicle.features().childSeat(), vehicle.features().wheelchairAccessible());
        return Vehicle.of(vehicle.category(), vehicle.make(), vehicle.model(), vehicle.maxPax(), vehicle.imageId(),
                features);
    }
}
