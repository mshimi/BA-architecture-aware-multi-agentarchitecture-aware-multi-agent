package com.example.demo.transfers.internal.queries;

import com.example.demo.shared.Page;
import com.example.demo.shared.annotations.Queries;
import com.example.demo.transfers.internal.domain.suppliertransfer.TripState;
import com.example.demo.transfers.internal.domain.vehicle.SupplierVehicleState;
import com.example.demo.transfers.internal.infrastructure.external.GeographyGateway;
import com.example.demo.transfers.internal.infrastructure.external.SupplierGateway;
import com.example.demo.transfers.internal.infrastructure.external.SupplierGateway.SupplierInfo;
import com.example.demo.transfers.internal.infrastructure.external.TransferRefGateway;
import com.example.demo.transfers.internal.infrastructure.external.TransferRefGateway.VehicleInfo;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import com.example.demo.shared.web.PageClamp;

/**
 * Read-side handler implementing the module's {@link TransfersQueries}. Projects the aggregate and its children
 * via the read repositories, then <strong>enriches</strong> each page with labels resolved from other modules:
 * supplier names ({@code supplier}), vehicle make/model/category ({@code transferref}) and area names
 * ({@code geography}). References are resolved per page (batched where a batch lookup exists) — never row-by-row
 * inside the mapping.
 */
@Queries
class TransfersQueriesHandler implements TransfersQueries {

    private final SupplierTransferReadRepository supplierTransfers;
    private final SupplierVehicleReadRepository supplierVehicles;
    private final TripReadRepository trips;
    private final SupplierGateway suppliers;
    private final TransferRefGateway transferRef;
    private final GeographyGateway geography;

    TransfersQueriesHandler(SupplierTransferReadRepository supplierTransfers,
            SupplierVehicleReadRepository supplierVehicles, TripReadRepository trips, SupplierGateway suppliers,
            TransferRefGateway transferRef, GeographyGateway geography) {
        this.supplierTransfers = supplierTransfers;
        this.supplierVehicles = supplierVehicles;
        this.trips = trips;
        this.suppliers = suppliers;
        this.transferRef = transferRef;
        this.geography = geography;
    }

    // ── Supplier transfers (list + detail) ──────────────────────────────────────────

    @Override
    public Page<TransferView> searchTransfers(TransfersSearch.Transfers criteria) {
        TransfersSearch.Transfers c = criteria != null ? criteria : new TransfersSearch.Transfers(0, 0);
        org.springframework.data.domain.Page<SupplierTransferReadRepository.Row> rows =
                supplierTransfers.search(pageable(c.page(), c.size(), "supplierId"));
        Set<UUID> supplierIds = rows.getContent().stream()
                .map(SupplierTransferReadRepository.Row::supplierId).collect(Collectors.toSet());
        Map<UUID, String> names = supplierNames(supplierIds);
        List<TransferView> items = rows.getContent().stream()
                .map(r -> toView(r, names.get(r.supplierId()))).toList();
        return toPage(items, rows);
    }

    @Override
    public Optional<TransferView> transfer(UUID supplierId) {
        return supplierTransfers.findBySupplier(supplierId)
                .map(r -> toView(r, suppliers.supplier(supplierId)
                        .map(SupplierInfo::companyName).orElse(null)));
    }

    private static TransferView toView(SupplierTransferReadRepository.Row r, String supplierName) {
        return new TransferView(r.supplierId(), supplierName, r.activeVehicleCount(), r.activeTripCount(),
                r.coveredAreaCount(), r.cancellationPolicy(), r.horizonDays(), r.releaseHours(), r.currency(),
                r.configStatus());
    }

    private Map<UUID, String> supplierNames(Set<UUID> ids) {
        if (ids.isEmpty()) {
            return Map.of();
        }
        Map<UUID, String> names = new HashMap<>();
        for (SupplierInfo s : suppliers.suppliers(ids)) {
            names.put(s.id(), s.companyName());
        }
        return names;
    }

    // ── Vehicles ────────────────────────────────────────────────────────────────────

    @Override
    public Page<TransferVehicleView> searchVehicles(UUID supplierId, TransfersSearch.Vehicles criteria) {
        TransfersSearch.Vehicles c = criteria != null ? criteria : new TransfersSearch.Vehicles(null, 0, 0);
        Pageable pageable = pageable(c.page(), c.size(), "id");
        org.springframework.data.domain.Page<SupplierVehicleReadRepository.Row> rows = c.status() != null
                ? supplierVehicles.searchByStatus(supplierId, c.status(), pageable)
                : supplierVehicles.searchExcluding(supplierId, SupplierVehicleState.Status.RETIRED, pageable);

        Set<UUID> vehicleIds = rows.getContent().stream()
                .map(SupplierVehicleReadRepository.Row::vehicleId).collect(Collectors.toSet());
        Map<UUID, VehicleInfo> refs = referenceVehicles(vehicleIds);
        List<TransferVehicleView> items = rows.getContent().stream().map(r -> {
            VehicleInfo ref = refs.get(r.vehicleId());
            return new TransferVehicleView(r.id(), r.vehicleId(),
                    ref != null ? ref.make() : null, ref != null ? ref.model() : null,
                    ref != null ? ref.category() : null, r.maxPax(), r.imageId(), r.airConditioning(), r.wifi(),
                    r.childSeat(), r.wheelchairAccessible(), r.status());
        }).toList();
        return toPage(items, rows);
    }

    private Map<UUID, VehicleInfo> referenceVehicles(Set<UUID> vehicleIds) {
        Map<UUID, VehicleInfo> refs = new HashMap<>();
        for (UUID vehicleId : vehicleIds) {
            transferRef.vehicle(vehicleId).ifPresent(v -> refs.put(vehicleId, v));
        }
        return refs;
    }

    // ── Trips ───────────────────────────────────────────────────────────────────────

    @Override
    public Page<TransferTripView> searchTrips(UUID supplierId, TransfersSearch.Trips criteria) {
        TransfersSearch.Trips c = criteria != null ? criteria : new TransfersSearch.Trips(null, 0, 0);
        Pageable pageable = pageable(c.page(), c.size(), "id");
        org.springframework.data.domain.Page<TripReadRepository.Row> rows = c.status() != null
                ? trips.searchByStatus(supplierId, c.status(), pageable)
                : trips.searchExcluding(supplierId, TripState.Status.REMOVED, pageable);

        List<TripReadRepository.Row> content = rows.getContent();
        Set<UUID> areaIds = new HashSet<>();
        Set<UUID> supplierVehicleIds = new HashSet<>();
        for (TripReadRepository.Row r : content) {
            areaIds.add(r.startArea());
            areaIds.add(r.targetArea());
            supplierVehicleIds.add(r.vehicleId());
        }
        Map<UUID, AreaLabel> areaLabels = areaLabels(areaIds);
        Map<UUID, VehicleDisplay> vehicleDisplays = vehicleDisplays(supplierVehicleIds);

        List<TransferTripView> items = content.stream().map(r -> {
            AreaLabel start = areaLabels.get(r.startArea());
            AreaLabel target = areaLabels.get(r.targetArea());
            VehicleDisplay vehicle = vehicleDisplays.get(r.vehicleId());
            return new TransferTripView(
                    r.id(), r.vehicleId(),
                    vehicle != null ? vehicle.label() : null, vehicle != null ? vehicle.imageId() : null,
                    r.startArea(), start != null ? start.name() : null, start != null ? start.city() : null,
                    r.targetArea(), target != null ? target.name() : null, target != null ? target.city() : null,
                    r.priceAmount(), r.priceCurrency(), r.status());
        }).toList();
        return toPage(items, rows);
    }

    /**
     * Resolve each area id to its name and parent-city name (both supplied by the geography gateway, which
     * resolves the translated city name to English to match the module's English-only labels).
     */
    private Map<UUID, AreaLabel> areaLabels(Set<UUID> areaIds) {
        Map<UUID, AreaLabel> labels = new HashMap<>();
        for (UUID areaId : areaIds) {
            geography.area(areaId).ifPresent(a -> labels.put(areaId, new AreaLabel(a.name(), a.city())));
        }
        return labels;
    }

    /** An area's resolved labels for the trip table: its own name and its parent city's name. */
    private record AreaLabel(String name, String city) {
    }

    /**
     * Resolve each supplier-vehicle id to its display info — a "make model" label and a cover image id — via its
     * {@code transferref} reference vehicle. The image is the supplier vehicle's own image when it has one,
     * otherwise the reference vehicle's image (the generic make/model photo).
     */
    private Map<UUID, VehicleDisplay> vehicleDisplays(Set<UUID> supplierVehicleIds) {
        if (supplierVehicleIds.isEmpty()) {
            return Map.of();
        }
        Map<UUID, VehicleDisplay> displays = new HashMap<>();
        for (SupplierVehicleReadRepository.Ref ref : supplierVehicles.findRefsByIds(supplierVehicleIds)) {
            VehicleInfo reference = transferRef.vehicle(ref.vehicleId()).orElse(null);
            String label = reference != null ? (reference.make() + " " + reference.model()).trim() : null;
            UUID imageId = ref.imageId() != null ? ref.imageId()
                    : (reference != null ? reference.imageId() : null);
            displays.put(ref.id(), new VehicleDisplay(label, imageId));
        }
        return displays;
    }

    /** A trip's vehicle display info: its "make model" label and cover image id (supplier image, else reference). */
    private record VehicleDisplay(String label, UUID imageId) {
    }

    // ── Paging helpers ───────────────────────────────────────────────────────────────

    private static Pageable pageable(int rawPage, int rawSize, String sortProperty) {
        int page = PageClamp.page(rawPage);
        int size = PageClamp.size(rawSize);
        return PageRequest.of(page, size, Sort.by(sortProperty));
    }

    private static <T> Page<T> toPage(List<T> items, org.springframework.data.domain.Page<?> source) {
        return new Page<>(items, source.getNumber(), source.getSize(), source.getTotalElements());
    }
}
