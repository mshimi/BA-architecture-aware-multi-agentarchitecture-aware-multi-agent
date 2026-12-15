package com.example.demo.transfers.internal.domain.suppliertransfer;

import com.example.demo.transfers.TransfersEvent;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.Collection;
import java.util.List;
import java.util.UUID;
import org.springframework.data.domain.AbstractAggregateRoot;

/**
 * Shared reflection plumbing for the {@link SupplierTransfer} aggregate tests.
 *
 * <p>The aggregate has no getters by design, so tests observe it the same way production does — through its
 * domain events — plus two reflective reads the events cannot provide:
 * <ul>
 *   <li>{@link #events} — {@code domainEvents()} is protected on {@link AbstractAggregateRoot}; read it the way
 *       the existing currency-change test (and the order tests) do.</li>
 *   <li>{@link #tripIds} — {@code TripRegistered} carries the <em>vehicle</em> id, not the new trip's id
 *       (documented defect D5), so a test that must address a trip (activate / deactivate / remove it) has no
 *       event to learn the id from and digs it out of the collection instead. Production callers get trip ids
 *       from the read side.</li>
 * </ul>
 */
final class TransferAggregateTestSupport {

    private TransferAggregateTestSupport() {
    }

    /** All domain events registered so far, in registration order. */
    @SuppressWarnings("unchecked")
    static List<Object> events(AbstractAggregateRoot<?> aggregate) {
        try {
            Method domainEvents = AbstractAggregateRoot.class.getDeclaredMethod("domainEvents");
            domainEvents.setAccessible(true);
            return List.copyOf((Collection<Object>) domainEvents.invoke(aggregate));
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException(e);
        }
    }

    /** The registered events of one type, in registration order. */
    static <T> List<T> events(AbstractAggregateRoot<?> aggregate, Class<T> type) {
        return events(aggregate).stream().filter(type::isInstance).map(type::cast).toList();
    }

    /** The supplier-vehicle id minted by the most recent {@code registerVehicle} (published only on its event). */
    static UUID lastRegisteredVehicleId(SupplierTransfer transfer) {
        List<TransfersEvent.VehicleRegistered> registered =
                events(transfer, TransfersEvent.VehicleRegistered.class);
        if (registered.isEmpty()) {
            throw new IllegalStateException("no vehicle has been registered");
        }
        return registered.get(registered.size() - 1).supplierVehicleId();
    }

    /** The ids of all trips currently held in the aggregate's collection, in registration order. */
    static List<UUID> tripIds(SupplierTransfer transfer) {
        try {
            Field tripsField = SupplierTransfer.class.getDeclaredField("trips");
            tripsField.setAccessible(true);
            Trips trips = (Trips) tripsField.get(transfer);
            Field listField = Trips.class.getDeclaredField("trips");
            listField.setAccessible(true);
            @SuppressWarnings("unchecked")
            List<Trip> list = (List<Trip>) listField.get(trips);
            return list.stream().map(TransferAggregateTestSupport::idOf).toList();
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException(e);
        }
    }

    private static UUID idOf(Trip trip) {
        try {
            Field id = Trip.class.getDeclaredField("id");
            id.setAccessible(true);
            return (UUID) id.get(trip);
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException(e);
        }
    }
}
