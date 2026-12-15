package com.example.demo.fulfilment.internal.domain.agreement;

import com.example.demo.fulfilment.internal.domain.money.Cost;
import com.example.demo.fulfilment.internal.domain.money.CostChange;
import com.example.demo.fulfilment.internal.domain.money.CreditFunding;
import com.example.demo.fulfilment.internal.domain.money.Sales;
import com.example.demo.fulfilment.internal.domain.money.SalesChange;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/**
 * The base of every kind's builder — the only way to fill the parent's fields from outside it.
 *
 * <p>Lifted out of {@link Booking} so the entity holds only what a booking IS. The price is that the fields
 * it writes are package-private rather than {@code private}: a class can only reach another's {@code private}
 * members from inside it, so moving the builder out is exactly the trade of encapsulation for a smaller
 * entity. Nothing outside this package can see them.
 *
 * <p>Self-typed so a kind's builder chains its own type: {@code builder.reference(r).trip(t)}.
 */
public abstract class BookingBuilder<T extends BookingBuilder<T>> {

    private final Booking booking;

    protected BookingBuilder(Booking booking) {
        this.booking = booking;
    }

    public T id(UUID id) {
        booking.id = id;
        return self();
    }

    public T reference(BookingReference reference) {
        booking.reference = reference;
        return self();
    }

    public T ownerId(UUID ownerId) {
        booking.ownerId = ownerId;
        return self();
    }

    public T orderId(UUID orderId) {
        booking.orderId = orderId;
        return self();
    }

    public T orderReference(String orderReference) {
        booking.orderReference = orderReference;
        return self();
    }

    public T orderItemId(UUID orderItemId) {
        booking.orderItemId = orderItemId;
        return self();
    }

    public T agreementStatus(AgreementStatus agreementStatus) {
        booking.agreementStatus = agreementStatus;
        return self();
    }

    public T state(BookingState state) {
        booking.state = state;
        return self();
    }

    public T totalSales(Sales totalSales) {
        booking.totalSales = totalSales;
        return self();
    }

    public T creditFunding(CreditFunding creditFunding) {
        booking.creditFunding = creditFunding;
        return self();
    }

    public T totalCost(Cost totalCost) {
        booking.totalCost = totalCost;
        return self();
    }

    public T salesHistory(List<SalesChange> salesHistory) {
        booking.salesHistory = salesHistory == null ? new ArrayList<>() : new ArrayList<>(salesHistory);
        return self();
    }

    public T costHistory(List<CostChange> costHistory) {
        booking.costHistory = costHistory == null ? new ArrayList<>() : new ArrayList<>(costHistory);
        return self();
    }

    public T payments(List<Payment> payments) {
        booking.payments = payments == null ? new ArrayList<>() : new ArrayList<>(payments);
        return self();
    }

    public T createdAt(Instant createdAt) {
        booking.createdAt = createdAt;
        return self();
    }

    public T updatedAt(Instant updatedAt) {
        booking.updatedAt = updatedAt;
        return self();
    }

    /** The concrete builder, so chaining keeps its type. */
    protected abstract T self();
}
