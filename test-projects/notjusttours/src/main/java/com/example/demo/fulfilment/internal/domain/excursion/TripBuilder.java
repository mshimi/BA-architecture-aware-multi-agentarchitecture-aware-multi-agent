package com.example.demo.fulfilment.internal.domain.excursion;

import com.example.demo.fulfilment.internal.domain.service.BookingFields;
import com.example.demo.fulfilment.internal.domain.cancellation.Cancellation;
import com.example.demo.fulfilment.internal.domain.cancellation.CancellationPolicy;
import com.example.demo.fulfilment.internal.domain.money.Cost;
import com.example.demo.fulfilment.internal.domain.lifecycle.CustomerState;
import com.example.demo.fulfilment.internal.domain.service.Origin;
import com.example.demo.fulfilment.internal.domain.service.Party;
import com.example.demo.fulfilment.internal.domain.money.Sales;
import com.example.demo.fulfilment.internal.domain.lifecycle.SupplierState;
import java.util.UUID;

/** Assembles a {@link Trip}. Lifted out of the entity; writes its package-private fields. */
public class TripBuilder {

    private final Trip trip = new Trip();

    TripBuilder() {
    }

    public TripBuilder id(UUID id) {
        trip.id = id;
        return this;
    }

    public TripBuilder excursionRef(ExcursionRef excursionRef) {
        trip.excursionRef = excursionRef;
        return this;
    }

    public TripBuilder excursionKind(ExcursionSnapshot.Kind excursionKind) {
        trip.excursionKind = excursionKind;
        return this;
    }

    public TripBuilder origin(Origin origin) {
        trip.origin = origin;
        return this;
    }

    public TripBuilder customerState(CustomerState customerState) {
        trip.customerState = customerState;
        return this;
    }

    public TripBuilder supplierState(SupplierState supplierState) {
        trip.supplierState = supplierState;
        return this;
    }

    public TripBuilder orderId(UUID orderId) {
        trip.orderId = orderId;
        return this;
    }

    public TripBuilder orderItemId(UUID orderItemId) {
        trip.orderItemId = orderItemId;
        return this;
    }

    public TripBuilder schedule(Schedule schedule) {
        trip.schedule = schedule;
        return this;
    }

    public TripBuilder party(Party party) {
        trip.party = party;
        return this;
    }

    public TripBuilder cancellationPolicy(CancellationPolicy cancellationPolicy) {
        trip.cancellationPolicy = cancellationPolicy;
        return this;
    }

    /**
     * The only way {@code originalSales} is ever set — its columns are {@code updatable = false}, so this
     * runs once, at mint, or the figure is lost for the trip's whole life.
     */
    public TripBuilder originalSales(Sales originalSales) {
        trip.originalSales = originalSales;
        return this;
    }

    /** The only way {@code originalCost} is ever set — see {@link #originalSales}. */
    public TripBuilder originalCost(Cost originalCost) {
        trip.originalCost = originalCost;
        return this;
    }

    public TripBuilder totalSales(Sales totalSales) {
        trip.totalSales = totalSales;
        return this;
    }

    public TripBuilder totalCost(Cost totalCost) {
        trip.totalCost = totalCost;
        return this;
    }

    public TripBuilder tripSales(Sales tripSales) {
        trip.tripSales = tripSales;
        return this;
    }

    public TripBuilder tripCost(Cost tripCost) {
        trip.tripCost = tripCost;
        return this;
    }

    public TripBuilder tripBreakdown(TripBreakdown tripBreakdown) {
        trip.tripBreakdown = tripBreakdown;
        return this;
    }

    public TripBuilder bookingFields(BookingFields bookingFields) {
        trip.bookingFields = bookingFields;
        return this;
    }

    public TripBuilder excursionSnapshot(ExcursionSnapshot excursionSnapshot) {
        trip.excursionSnapshot = excursionSnapshot;
        return this;
    }

    public TripBuilder cancellation(Cancellation cancellation) {
        trip.cancellation = cancellation;
        return this;
    }


    public TripBuilder meetingPoint(MeetingPoint meetingPoint) {
        trip.meetingPoint = meetingPoint;
        return this;
    }

    public TripBuilder pickup(Pickup pickup) {
        trip.pickup = pickup;
        return this;
    }

    public Trip build() {
        return trip;
    }
}
