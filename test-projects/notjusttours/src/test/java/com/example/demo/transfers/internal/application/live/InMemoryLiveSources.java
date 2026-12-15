package com.example.demo.transfers.internal.application.live;

import com.example.demo.transfers.internal.domain.suppliertransfer.TripState;
import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

/**
 * In-memory stand-ins for the package-private "source read" repositories the live recompute leans on. Each fake
 * implements the real Spring-Data interface directly (they only declare query methods, so a map suffices), which
 * keeps the factory / recompute wiring identical to production.
 */
final class InMemoryLiveSources {

    private InMemoryLiveSources() {
    }

    /** Trips by id, with the fan-out lookups filtered exactly like the JPQL (by status parameter). */
    static class Trips implements TripLiveSourceRepository {

        private final Map<UUID, TripSource> byId = new HashMap<>();

        Trips with(UUID tripId, TripSource source) {
            byId.put(tripId, source);
            return this;
        }

        @Override
        public Optional<TripSource> findTripSource(UUID tripId) {
            return Optional.ofNullable(byId.get(tripId));
        }

        @Override
        public List<UUID> tripIdsBySupplier(UUID supplierId, TripState.Status status) {
            return idsWhere(source -> source.supplierId().equals(supplierId), status);
        }

        @Override
        public List<UUID> tripIdsByVehicle(UUID supplierVehicleId, TripState.Status status) {
            return idsWhere(source -> source.supplierVehicleId().equals(supplierVehicleId), status);
        }

        @Override
        public List<UUID> tripIdsByVehicles(Collection<UUID> supplierVehicleIds, TripState.Status status) {
            return idsWhere(source -> supplierVehicleIds.contains(source.supplierVehicleId()), status);
        }

        @Override
        public List<UUID> tripIdsByArea(UUID areaId, TripState.Status status) {
            return idsWhere(source -> source.startArea().equals(areaId) || source.targetArea().equals(areaId),
                    status);
        }

        @Override
        public List<UUID> allTripIds(TripState.Status status) {
            return idsWhere(source -> true, status);
        }

        private List<UUID> idsWhere(java.util.function.Predicate<TripSource> match, TripState.Status status) {
            return byId.entrySet().stream()
                    .filter(entry -> entry.getValue().status() == status && match.test(entry.getValue()))
                    .map(Map.Entry::getKey)
                    .toList();
        }
    }

    /** Supplier vehicles by id, plus the reference-vehicle reverse lookup. */
    static class Vehicles implements SupplierVehicleLiveSourceRepository {

        private final Map<UUID, VehicleSource> byId = new HashMap<>();

        Vehicles with(UUID supplierVehicleId, VehicleSource source) {
            byId.put(supplierVehicleId, source);
            return this;
        }

        @Override
        public Optional<VehicleSource> findVehicleSource(UUID supplierVehicleId) {
            return Optional.ofNullable(byId.get(supplierVehicleId));
        }

        @Override
        public List<UUID> supplierVehicleIdsByReference(UUID referenceVehicleId) {
            return byId.entrySet().stream()
                    .filter(entry -> entry.getValue().referenceVehicleId().equals(referenceVehicleId))
                    .map(Map.Entry::getKey)
                    .toList();
        }
    }

    /** Configs by owning supplier. */
    static class Configs implements ConfigLiveSourceRepository {

        private final Map<UUID, ConfigSource> bySupplier = new HashMap<>();

        Configs with(UUID supplierId, ConfigSource source) {
            bySupplier.put(supplierId, source);
            return this;
        }

        @Override
        public Optional<ConfigSource> findConfigBySupplier(UUID supplierId) {
            return Optional.ofNullable(bySupplier.get(supplierId));
        }
    }

    /** Supplier-transfer id → owning supplier id. */
    static class SupplierTransfers implements SupplierTransferLiveSourceRepository {

        private final Map<UUID, UUID> supplierByTransfer = new HashMap<>();

        SupplierTransfers with(UUID supplierTransferId, UUID supplierId) {
            supplierByTransfer.put(supplierTransferId, supplierId);
            return this;
        }

        @Override
        public Optional<UUID> findSupplierId(UUID supplierTransferId) {
            return Optional.ofNullable(supplierByTransfer.get(supplierTransferId));
        }
    }
}
