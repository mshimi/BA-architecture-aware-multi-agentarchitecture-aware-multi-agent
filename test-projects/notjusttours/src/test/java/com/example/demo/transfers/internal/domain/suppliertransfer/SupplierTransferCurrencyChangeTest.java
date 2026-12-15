package com.example.demo.transfers.internal.domain.suppliertransfer;

import static org.assertj.core.api.Assertions.assertThat;

import com.example.demo.shared.domain.money.Currency;
import com.example.demo.transfers.TransfersEvent;
import com.example.demo.transfers.internal.domain.vehicle.VehicleFeatures;
import java.lang.reflect.Method;
import java.math.BigDecimal;
import java.util.Collection;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.data.domain.AbstractAggregateRoot;

/**
 * The currency-change trip removal (transfers D1 / D2) — and the module's first tests.
 *
 * <p>Changing a transfer's currency removes every trip, because their prices were quoted in the old one. The
 * removal used to be silent: {@code Trips.removeAll()} flipped the states and the aggregate registered a single
 * {@code ConfigurationUpdated}. The live projection reacts to that by resweeping the transfer's <strong>active</strong>
 * trips — which these no longer are — so the removed trips fell outside the fan-out entirely and their
 * {@code transfer_lives} rows stayed LIVE, publicly searchable and bookable at old-currency prices until the 01:30
 * sweep. A {@code TripRemoved} per trip is what carries the removal to the projection.
 *
 * <p>{@code resetConfiguration} had the same problem plus a worse one: it swapped in the EUR defaults with no
 * currency comparison at all, leaving trips priced in the old currency under an EUR config — a mixed-currency
 * transfer, which the update path explicitly forbids.
 */
class SupplierTransferCurrencyChangeTest {

    private final UUID supplierId = UUID.randomUUID();
    private final UUID referenceVehicleId = UUID.randomUUID();

    /** Domain events are protected on the aggregate root; read them the way the order tests do. */
    @SuppressWarnings("unchecked")
    private static Collection<Object> events(SupplierTransfer transfer) {
        try {
            Method domainEvents = AbstractAggregateRoot.class.getDeclaredMethod("domainEvents");
            domainEvents.setAccessible(true);
            return (Collection<Object>) domainEvents.invoke(transfer);
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException(e);
        }
    }

    private static long tripRemovedCount(SupplierTransfer transfer) {
        return events(transfer).stream().filter(TransfersEvent.TripRemoved.class::isInstance).count();
    }

    /**
     * A transfer in {@code currency} with two registered trips on one vehicle.
     *
     * <p>{@code registerTrip} takes the <em>supplier</em> vehicle id, which {@code registerVehicle} mints
     * internally and only publishes on its event — so it is read back from there.
     */
    private SupplierTransfer transferWithTwoTrips(Currency currency) {
        SupplierTransfer transfer = SupplierTransfer.create(
                supplierId, CancellationPolicy.defaults(), 365, 48, currency);
        transfer.registerVehicle(referenceVehicleId, 7,
                VehicleFeatures.of(true, false, false, false), vehicleId -> true);

        UUID supplierVehicleId = events(transfer).stream()
                .filter(TransfersEvent.VehicleRegistered.class::isInstance)
                .map(TransfersEvent.VehicleRegistered.class::cast)
                .map(TransfersEvent.VehicleRegistered::supplierVehicleId)
                .findFirst()
                .orElseThrow();

        // A trip may only run on an ACTIVE vehicle; a freshly registered one starts as a draft.
        transfer.activateVehicle(supplierVehicleId, vehicleId -> true);

        transfer.registerTrip(supplierVehicleId, UUID.randomUUID(), UUID.randomUUID(), new BigDecimal("100.00"));
        transfer.registerTrip(supplierVehicleId, UUID.randomUUID(), UUID.randomUUID(), new BigDecimal("150.00"));
        return transfer;
    }

    @Test
    void changingTheCurrencyRaisesATripRemovedPerTrip() {
        SupplierTransfer transfer = transferWithTwoTrips(Currency.USD);

        transfer.updateConfiguration(CancellationPolicy.defaults(), 365, 48, Currency.EUR);

        assertThat(tripRemovedCount(transfer))
                .as("the projection only resweeps active trips, so each removal needs its own event")
                .isEqualTo(2);
    }

    @Test
    void keepingTheCurrencyRemovesNothing() {
        SupplierTransfer transfer = transferWithTwoTrips(Currency.USD);

        transfer.updateConfiguration(CancellationPolicy.defaults(), 180, 24, Currency.USD);

        assertThat(tripRemovedCount(transfer)).isZero();
    }

    @Test
    void resettingFromAnotherCurrencyRemovesTheTripsToo() {
        // The defaults are EUR, so resetting a USD transfer IS a currency change. It used to swap the config
        // without touching the trips, leaving USD-priced trips live under an EUR config.
        SupplierTransfer transfer = transferWithTwoTrips(Currency.USD);

        transfer.resetConfiguration();

        assertThat(tripRemovedCount(transfer)).isEqualTo(2);
    }

    @Test
    void resettingATransferAlreadyOnTheDefaultCurrencyKeepsItsTrips() {
        SupplierTransfer transfer = transferWithTwoTrips(Currency.EUR);

        transfer.resetConfiguration();

        assertThat(tripRemovedCount(transfer))
                .as("nothing about the pricing changed, so the trips are still valid")
                .isZero();
    }
}
