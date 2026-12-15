package com.example.demo.fulfilment.internal.queries.admin;

import com.example.demo.fulfilment.internal.domain.agreement.Booking;
import com.example.demo.fulfilment.internal.domain.agreement.BookingState;
import com.example.demo.fulfilment.internal.domain.agreement.ClosureChecker;
import com.example.demo.fulfilment.internal.domain.agreement.Payment;
import com.example.demo.fulfilment.internal.domain.cancellation.Cancellation;
import com.example.demo.fulfilment.internal.domain.cancellation.CancellationPolicy;
import com.example.demo.fulfilment.internal.domain.excursion.ExcursionBooking;
import com.example.demo.fulfilment.internal.domain.excursion.ExcursionSnapshot;
import com.example.demo.fulfilment.internal.domain.excursion.Pickup;
import com.example.demo.fulfilment.internal.domain.excursion.Schedule;
import com.example.demo.fulfilment.internal.domain.excursion.Trip;
import com.example.demo.fulfilment.internal.domain.lifecycle.CustomerState;
import com.example.demo.fulfilment.internal.domain.lifecycle.SupplierState;
import com.example.demo.fulfilment.internal.domain.money.Cost;
import com.example.demo.fulfilment.internal.domain.money.CostChange;
import com.example.demo.fulfilment.internal.domain.money.Sales;
import com.example.demo.fulfilment.internal.domain.money.SalesChange;
import com.example.demo.fulfilment.internal.domain.operations.NoShowRecord;
import com.example.demo.fulfilment.internal.domain.service.BookingFields;
import com.example.demo.fulfilment.internal.domain.service.Origin;
import com.example.demo.fulfilment.internal.domain.service.Party;
import com.example.demo.fulfilment.internal.domain.service.PickupTime;
import com.example.demo.fulfilment.internal.domain.service.Place;
import com.example.demo.fulfilment.internal.domain.transfer.FlightDetails;
import com.example.demo.fulfilment.internal.domain.transfer.Ride;
import com.example.demo.fulfilment.internal.domain.transfer.TransferBooking;
import com.example.demo.fulfilment.internal.domain.transfer.Vehicle;
import com.example.demo.shared.domain.money.Money;
import com.example.demo.shared.domain.time.BusinessTime;
import java.time.Clock;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.Comparator;
import java.util.List;
import java.util.Objects;
import java.util.UUID;
import java.util.function.Function;
import org.springframework.stereotype.Component;

/**
 * Derives the office's views from the aggregate — mechanical translation, no judgement: unlike the
 * customer mapper, nothing is masked here and nothing is decided (the write side's gates are surfaced
 * as facts, not re-derived). Supplier names arrive as a resolver the READER builds per page, so a list
 * of forty rows costs one supplier query, not forty.
 */
@Component("fulfilmentAdminBookingMapper")
class AdminBookingMapper {

    private final Clock clock;

    AdminBookingMapper(Clock clock) {
        this.clock = clock;
    }

    // ── the detail ──────────────────────────────────────────────────────────────────────────

    /** The full admin view — null when the kind has no admin surface yet (safari, one day). */
    AdminBookingView toView(Booking booking, Function<UUID, String> supplierName) {
        if (booking instanceof ExcursionBooking excursion) {
            return excursionView(excursion, supplierName);
        }
        if (booking instanceof TransferBooking transfer) {
            return transferView(transfer, supplierName);
        }
        return null;
    }

    private AdminBookingView excursionView(ExcursionBooking booking, Function<UUID, String> supplierName) {
        return new AdminBookingView.ExcursionAdminBookingView(
                booking.referenceValue(),
                booking.id(),
                booking.ownerId(),
                name(booking.agreementStatus()),
                stamp(booking.state()),
                booking.operationalChangesAllowed(),
                closure(booking.closureCheck()),
                bookingMoney(booking),
                order(booking),
                booking.createdAt(),
                booking.updatedAt(),
                trip(booking.trip(), supplierName));
    }

    private AdminBookingView transferView(TransferBooking booking, Function<UUID, String> supplierName) {
        return new AdminBookingView.TransferAdminBookingView(
                booking.referenceValue(),
                booking.id(),
                booking.ownerId(),
                name(booking.agreementStatus()),
                stamp(booking.state()),
                booking.operationalChangesAllowed(),
                closure(booking.closureCheck()),
                bookingMoney(booking),
                order(booking),
                booking.createdAt(),
                booking.updatedAt(),
                booking.rides().stream().map(ride -> ride(ride, supplierName)).toList());
    }

    private AdminBookingView.TripAdminView trip(Trip trip, Function<UUID, String> supplierName) {
        if (trip == null) {
            return null;
        }
        Schedule schedule = trip.schedule();
        ExcursionSnapshot snapshot = trip.excursionSnapshot();
        UUID supplierId = trip.supplierId();
        return new AdminBookingView.TripAdminView(
                trip.id(),
                trip.excursionRef() == null ? null : trip.excursionRef().excursionId(),
                trip.excursionRef() == null ? null : trip.excursionRef().slug(),
                snapshot == null ? null : snapshot.title(),
                name(trip.excursionKind()),
                supplierId,
                supplierName.apply(supplierId),
                schedule == null ? null : schedule.departureDate(),
                schedule == null ? null : schedule.timeSlot(),
                schedule == null ? null : schedule.departureAt(),
                party(trip.party()),
                meetingPoint(trip),
                origin(trip.origin()),
                stamp(trip.customerState()),
                stamp(trip.supplierState()),
                pickup(trip.pickup()),
                new AdminBookingView.TripMoneyView(
                        sales(trip.totalSales()), money(trip.totalCost()),
                        sales(trip.originalSales()), money(trip.originalCost()),
                        sales(trip.tripSales()), money(trip.tripCost())),
                policy(trip.cancellationPolicy()),
                cancellation(trip.cancellation()),
                noShow(trip.noShow()),
                fields(trip.bookingFields()));
    }

    private AdminBookingView.PickupAdminView pickup(Pickup pickup) {
        if (pickup == null) {
            return null;
        }
        Place location = pickup.location();
        return new AdminBookingView.PickupAdminView(
                pickup.id(),
                location == null ? null : location.name(),
                location == null ? null : name(location.type()),
                pickup.pickupTime(),
                stamp(pickup.pickupTimeState()),
                sales(pickup.sales()),
                money(pickup.cost()),
                cancellation(pickup.cancellation()));
    }

    private AdminBookingView.RideAdminView ride(Ride ride, Function<UUID, String> supplierName) {
        UUID supplierId = ride.supplierId();
        return new AdminBookingView.RideAdminView(
                ride.id(),
                name(ride.direction()),
                ride.date(),
                ride.pickupTime(),
                stamp(ride.pickupTimeState()),
                ride.serviceMoment(),
                place(ride.from()),
                place(ride.to()),
                vehicle(ride.vehicle()),
                flight(ride.flightDetails()),
                ride.roomNumber(),
                ride.releaseHours(),
                supplierId,
                supplierName.apply(supplierId),
                ride.routeRef() == null ? null : ride.routeRef().routeId(),
                party(ride.party()),
                origin(ride.origin()),
                stamp(ride.customerState()),
                stamp(ride.supplierState()),
                sales(ride.sales()),
                money(ride.cost()),
                policy(ride.cancellationPolicy()),
                cancellation(ride.cancellation()),
                noShow(ride.noShow()),
                fields(ride.bookingFields()));
    }

    // ── the list row ────────────────────────────────────────────────────────────────────────

    /** One table row — null when the kind has no admin surface yet. */
    AdminBookingRowView toRow(Booking booking) {
        if (booking instanceof ExcursionBooking excursion) {
            Trip trip = excursion.trip();
            ExcursionSnapshot snapshot = trip == null ? null : trip.excursionSnapshot();
            return row(booking, trip == null || trip.schedule() == null ? null
                            : trip.schedule().departureDate(),
                    snapshot == null ? null : snapshot.title(), null, 1);
        }
        if (booking instanceof TransferBooking transfer) {
            List<Ride> rides = transfer.rides();
            LocalDate first = rides.stream().map(Ride::date).filter(Objects::nonNull)
                    .min(Comparator.naturalOrder()).orElse(null);
            String route = rides.isEmpty() ? null : routeSummary(rides.getFirst());
            return row(booking, first, null, route, rides.size());
        }
        return null;
    }

    private AdminBookingRowView row(Booking booking, LocalDate serviceDate,
            com.example.demo.shared.domain.i18n.Translated<String> title, String route, int services) {
        return new AdminBookingRowView(
                booking.referenceValue(),
                booking.kind().name(),
                name(booking.agreementStatus()),
                stamp(booking.state()),
                booking.ownerId(),
                booking.createdAt(),
                serviceDate,
                title,
                route,
                services,
                sales(booking.totalSales()),
                money(booking.totalCost()));
    }

    /** "Airport → Hotel Azure" — enough for a row to say what was bought. */
    private String routeSummary(Ride ride) {
        String from = placeName(ride.from());
        String to = placeName(ride.to());
        if (from == null && to == null) {
            return null;
        }
        return (from == null ? "?" : from) + " → " + (to == null ? "?" : to);
    }

    private String placeName(Place place) {
        if (place == null || place.name() == null) {
            return null;
        }
        String english = place.name().get(com.example.demo.language.Language.ENGLISH);
        if (english != null) {
            return english;
        }
        return place.name().raw().values().stream().findFirst().orElse(null);
    }

    // ── the board rows ──────────────────────────────────────────────────────────────────────

    AdminBoardView.TripRow toTripRow(ExcursionBooking booking, Function<UUID, String> supplierName) {
        Trip trip = booking.trip();
        if (trip == null) {
            return null;
        }
        Schedule schedule = trip.schedule();
        ExcursionSnapshot snapshot = trip.excursionSnapshot();
        Pickup pickup = trip.pickup();
        boolean pickupStanding = pickup != null && !pickup.isCancelled();
        UUID supplierId = trip.supplierId();
        return new AdminBoardView.TripRow(
                trip.id(),
                booking.referenceValue(),
                booking.ownerId(),
                name(booking.agreementStatus()),
                booking.state() == null ? null : name(booking.state().status()),
                schedule == null ? null : schedule.departureDate(),
                schedule == null ? null : schedule.timeSlot(),
                schedule == null ? null : schedule.departureAt(),
                snapshot == null ? null : snapshot.title(),
                trip.excursionRef() == null ? null : trip.excursionRef().slug(),
                name(trip.excursionKind()),
                supplierId,
                supplierName.apply(supplierId),
                party(trip.party()),
                stamp(trip.customerState()),
                stamp(trip.supplierState()),
                pickupStanding,
                pickupStanding ? pickup.pickupTime() : null,
                pickupStanding && pickup.pickupTimeState() != null
                        ? name(pickup.pickupTimeState().status()) : null,
                sales(trip.totalSales()),
                money(trip.totalCost()),
                booking.createdAt());
    }

    AdminBoardView.RideRow toRideRow(TransferBooking booking, Ride ride,
            Function<UUID, String> supplierName) {
        UUID supplierId = ride.supplierId();
        AdminBookingView.PlaceView from = place(ride.from());
        AdminBookingView.PlaceView to = place(ride.to());
        return new AdminBoardView.RideRow(
                ride.id(),
                booking.referenceValue(),
                booking.ownerId(),
                name(booking.agreementStatus()),
                booking.state() == null ? null : name(booking.state().status()),
                ride.date(),
                ride.pickupTime(),
                ride.pickupTimeState() == null ? null : name(ride.pickupTimeState().status()),
                ride.serviceMoment(),
                name(ride.direction()),
                from == null ? null : from.name(),
                from == null ? null : from.type(),
                to == null ? null : to.name(),
                to == null ? null : to.type(),
                flight(ride.flightDetails()),
                ride.roomNumber(),
                ride.vehicle() == null ? null : ride.vehicle().category(),
                supplierId,
                supplierName.apply(supplierId),
                party(ride.party()),
                stamp(ride.customerState()),
                stamp(ride.supplierState()),
                sales(ride.sales()),
                money(ride.cost()),
                ride.releaseHours(),
                booking.createdAt());
    }

    // ── shared translations ─────────────────────────────────────────────────────────────────

    private AdminBookingView.ClosureView closure(ClosureChecker checker) {
        return new AdminBookingView.ClosureView(checker.isClosable(),
                checker.unfinished().stream()
                        .map(item -> new AdminBookingView.ClosureItemView(item.serviceId(),
                                item.requirement().name()))
                        .toList());
    }

    private AdminBookingView.BookingMoneyView bookingMoney(Booking booking) {
        Money creditPaid = booking.creditFunding() == null ? null : booking.creditFunding().creditPaid();
        return new AdminBookingView.BookingMoneyView(
                sales(booking.totalSales()),
                money(booking.totalCost()),
                money(creditPaid),
                booking.salesHistory().stream().map(this::change).toList(),
                booking.costHistory().stream().map(this::change).toList(),
                booking.payments().stream().map(this::payment).toList());
    }

    private AdminBookingView.MoneyChangeView change(SalesChange change) {
        return new AdminBookingView.MoneyChangeView(
                change.figure() == null ? null : money(change.figure().money()),
                change.note(), change.at(), change.by());
    }

    private AdminBookingView.MoneyChangeView change(CostChange change) {
        return new AdminBookingView.MoneyChangeView(
                change.figure() == null ? null : money(change.figure().money()),
                change.note(), change.at(), change.by());
    }

    private AdminBookingView.PaymentView payment(Payment payment) {
        return new AdminBookingView.PaymentView(
                name(payment.kind()),
                money(payment.money()),
                name(payment.status()),
                payment.paymentId(),
                name(payment.scope()));
    }

    private AdminBookingView.OrderRefView order(Booking booking) {
        return new AdminBookingView.OrderRefView(booking.orderId(), booking.orderReference(),
                booking.orderItemId());
    }

    private AdminBookingView.CancellationRecordView cancellation(Cancellation record) {
        if (record == null) {
            return null;
        }
        return new AdminBookingView.CancellationRecordView(
                record.cancelledAt(),
                record.cancelledBy(),
                name(record.cancelledByRole()),
                name(record.reason()),
                record.note(),
                record.supplierNote(),
                record.tierId(),
                record.refundBorneBySupplier(),
                record.chargedSales() == null ? null : money(record.chargedSales().money()),
                record.refundSales() == null ? null : money(record.refundSales().money()),
                record.chargedCost() == null ? null : money(record.chargedCost().money()),
                record.refundCost() == null ? null : money(record.refundCost().money()));
    }

    private AdminBookingView.NoShowRecordView noShow(NoShowRecord record) {
        if (record == null) {
            return null;
        }
        return new AdminBookingView.NoShowRecordView(
                record.recordedAt(),
                record.recordedBy(),
                name(record.recordedByRole()),
                record.note(),
                record.chargedSales() == null ? null : money(record.chargedSales().money()),
                record.refundSales() == null ? null : money(record.refundSales().money()),
                record.chargedCost() == null ? null : money(record.chargedCost().money()),
                record.refundCost() == null ? null : money(record.refundCost().money()));
    }

    private AdminBookingView.PolicyView policy(CancellationPolicy policy) {
        if (policy == null) {
            return null;
        }
        LocalDateTime now = BusinessTime.now(clock);
        return new AdminBookingView.PolicyView(
                policy.policyId(),
                policy.name(),
                policy.tiers().stream()
                        .sorted(Comparator.comparingInt(CancellationPolicy.Tier::refundPercent).reversed())
                        .map(tier -> new AdminBookingView.PolicyTierView(tier.id(), tier.refundPercent(),
                                tier.until(), tier.hoursBeforeDeparture()))
                        .toList(),
                policy.refundPercentAt(now));
    }

    private List<AdminBookingView.FieldView> fields(BookingFields fields) {
        if (fields == null) {
            return List.of();
        }
        return fields.fields().stream()
                .map(field -> new AdminBookingView.FieldView(
                        field.code(),
                        field.label(),
                        field.type() == null ? null : field.type().name(),
                        field.options(),
                        field.required(),
                        field.scope() == null ? null : field.scope().name(),
                        field.answers().stream()
                                .map(answer -> new AdminBookingView.AnswerView(answer.participantIndex(),
                                        answer.value()))
                                .toList()))
                .toList();
    }

    private AdminBookingView.OriginView origin(Origin origin) {
        if (origin == null) {
            return null;
        }
        return new AdminBookingView.OriginView(name(origin.kind()), origin.reason(), origin.replaces(),
                origin.createdAt(), origin.createdBy(), name(origin.createdByRole()));
    }


    private AdminBookingView.MeetingPointView meetingPoint(Trip trip) {
        if (trip.meetingPoint() != null && !trip.meetingPoint().isEmpty()) {
            return new AdminBookingView.MeetingPointView(trip.meetingPoint().description(),
                    trip.meetingPoint().address());
        }
        ExcursionSnapshot snapshot = trip.excursionSnapshot();
        if (snapshot == null
                || (snapshot.meetingPointDescription() == null && snapshot.meetingPointAddress() == null)) {
            return null;
        }
        return new AdminBookingView.MeetingPointView(snapshot.meetingPointDescription(),
                snapshot.meetingPointAddress());
    }

    private AdminBookingView.StampView stamp(BookingState state) {
        return state == null ? null
                : new AdminBookingView.StampView(name(state.status()), state.at(), state.note(), state.by());
    }

    private AdminBookingView.StampView stamp(CustomerState state) {
        return state == null ? null
                : new AdminBookingView.StampView(name(state.status()), state.at(), state.note(), state.by());
    }

    private AdminBookingView.StampView stamp(SupplierState state) {
        return state == null ? null
                : new AdminBookingView.StampView(name(state.status()), state.at(), state.note(), state.by());
    }

    private AdminBookingView.StampView stamp(PickupTime state) {
        return state == null ? null
                : new AdminBookingView.StampView(name(state.status()), state.at(), state.note(), state.by());
    }

    private AdminBookingView.PartyView party(Party party) {
        return party == null ? null : new AdminBookingView.PartyView(party.adults(), party.childAges());
    }

    private AdminBookingView.PlaceView place(Place place) {
        return place == null ? null
                : new AdminBookingView.PlaceView(place.name(), name(place.type()));
    }

    private AdminBookingView.VehicleView vehicle(Vehicle vehicle) {
        return vehicle == null ? null
                : new AdminBookingView.VehicleView(vehicle.category(), vehicle.make(), vehicle.model(),
                        vehicle.maxPax(), vehicle.imageId());
    }

    private AdminBookingView.FlightView flight(FlightDetails flight) {
        return switch (flight) {
            case null -> null;
            case FlightDetails.Arrival arrival -> new AdminBookingView.FlightView("ARRIVAL",
                    arrival.flightNumber(), arrival.departureAirport(), arrival.arrivalTime());
            case FlightDetails.Departure departure -> new AdminBookingView.FlightView("DEPARTURE",
                    departure.flightNumber(), departure.destinationAirport(), departure.takeoffTime());
        };
    }

    private AdminBookingView.SalesView sales(Sales sales) {
        if (sales == null) {
            return null;
        }
        return new AdminBookingView.SalesView(money(sales.money()), sales.netAmount(), sales.netAmountEur());
    }

    private AdminBookingView.MoneyView money(Cost cost) {
        return cost == null ? null : money(cost.money());
    }

    private AdminBookingView.MoneyView money(Money money) {
        return money == null ? null : new AdminBookingView.MoneyView(money.amount(), money.currency().name());
    }

    private String name(Enum<?> value) {
        return value == null ? null : value.name();
    }
}
