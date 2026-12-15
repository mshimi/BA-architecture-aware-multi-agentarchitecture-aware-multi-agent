package com.example.demo.fulfilment.internal.domain.transfer;

import com.example.demo.fulfilment.internal.domain.service.BookingFields;
import com.example.demo.fulfilment.internal.domain.cancellation.Cancellation;
import com.example.demo.fulfilment.internal.domain.cancellation.CancellationPolicy;
import com.example.demo.fulfilment.internal.domain.money.Cost;
import com.example.demo.fulfilment.internal.domain.lifecycle.CustomerState;
import com.example.demo.fulfilment.internal.domain.service.Origin;
import com.example.demo.fulfilment.internal.domain.service.PickupTime;
import com.example.demo.fulfilment.internal.domain.service.Party;
import com.example.demo.fulfilment.internal.domain.service.Place;
import com.example.demo.fulfilment.internal.domain.money.Sales;
import com.example.demo.fulfilment.internal.domain.lifecycle.SupplierState;
import com.example.demo.fulfilment.internal.domain.money.TransferBreakdown;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.UUID;

/** Assembles a {@link Ride}. Lifted out of the entity; writes its package-private fields. */
public class RideBuilder {

    private final Ride ride = new Ride();

    RideBuilder() {
    }

    public RideBuilder id(UUID id) {
        ride.id = id;
        return this;
    }

    public RideBuilder routeRef(RouteRef routeRef) {
        ride.routeRef = routeRef;
        return this;
    }

    public RideBuilder origin(Origin origin) {
        ride.origin = origin;
        return this;
    }

    public RideBuilder customerState(CustomerState customerState) {
        ride.customerState = customerState;
        return this;
    }

    public RideBuilder supplierState(SupplierState supplierState) {
        ride.supplierState = supplierState;
        return this;
    }

    public RideBuilder orderId(UUID orderId) {
        ride.orderId = orderId;
        return this;
    }

    public RideBuilder orderItemId(UUID orderItemId) {
        ride.orderItemId = orderItemId;
        return this;
    }

    public RideBuilder direction(Ride.Direction direction) {
        ride.direction = direction;
        return this;
    }

    public RideBuilder from(Place from) {
        ride.from = from;
        return this;
    }

    public RideBuilder to(Place to) {
        ride.to = to;
        return this;
    }

    public RideBuilder date(LocalDate date) {
        ride.date = date;
        return this;
    }

    public RideBuilder pickupTime(LocalTime pickupTime) {
        ride.pickupTime = pickupTime;
        return this;
    }

    /** The zone the ride's date + pickup time are wall time in. */
    public RideBuilder zoneId(String zoneId) {
        ride.zoneId = zoneId;
        return this;
    }

    public RideBuilder pickupTimeState(PickupTime pickupTimeState) {
        ride.pickupTimeState = pickupTimeState;
        return this;
    }

    public RideBuilder flightDetails(FlightDetails flightDetails) {
        ride.flightDetails = flightDetails;
        return this;
    }

    public RideBuilder roomNumber(String roomNumber) {
        ride.roomNumber = roomNumber;
        return this;
    }

    public RideBuilder releaseHours(Integer releaseHours) {
        ride.releaseHours = releaseHours;
        return this;
    }

    public RideBuilder vehicle(Vehicle vehicle) {
        ride.vehicle = vehicle;
        return this;
    }

    public RideBuilder party(Party party) {
        ride.party = party;
        return this;
    }

    public RideBuilder cancellationPolicy(CancellationPolicy cancellationPolicy) {
        ride.cancellationPolicy = cancellationPolicy;
        return this;
    }

    public RideBuilder bookingFields(BookingFields bookingFields) {
        ride.bookingFields = bookingFields;
        return this;
    }

    public RideBuilder sales(Sales sales) {
        ride.sales = sales;
        return this;
    }

    public RideBuilder cost(Cost cost) {
        ride.cost = cost;
        return this;
    }

    public RideBuilder breakdown(TransferBreakdown breakdown) {
        ride.breakdown = breakdown;
        return this;
    }

    public RideBuilder cancellation(Cancellation cancellation) {
        ride.cancellation = cancellation;
        return this;
    }


    public Ride build() {
        return ride;
    }
}
