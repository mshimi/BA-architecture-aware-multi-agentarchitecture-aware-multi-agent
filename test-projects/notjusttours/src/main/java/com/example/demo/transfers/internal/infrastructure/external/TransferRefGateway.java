package com.example.demo.transfers.internal.infrastructure.external;

import com.example.demo.transferref.TransferRefQueries;
import com.example.demo.transferref.VehicleCategory;
import com.example.demo.transferref.VehicleView;
import java.util.Optional;
import java.util.UUID;
import org.springframework.stereotype.Component;

/**
 * Anti-corruption gateway over the {@code transferref} module — the single place the transfers module reads
 * reference-vehicle and transfer-extra data. Wraps {@link TransferRefQueries} and maps its views to the
 * transfers-owned {@link VehicleInfo} / {@link ExtraInfo}. ({@link VehicleCategory} is a shared value enum,
 * carried through as-is since the transfers domain and read models already model it directly.)
 */
@Component
public class TransferRefGateway {

    private final TransferRefQueries transferRef;

    TransferRefGateway(TransferRefQueries transferRef) {
        this.transferRef = transferRef;
    }

    /** The reference vehicle, only if it is currently active (assignable). */
    public Optional<VehicleInfo> activeVehicle(UUID id) {
        return transferRef.activeVehicle(id).map(TransferRefGateway::toInfo);
    }

    /** The reference vehicle regardless of its lifecycle state (admin read). */
    public Optional<VehicleInfo> vehicle(UUID id) {
        return transferRef.vehicle(id).map(TransferRefGateway::toInfo);
    }

    /** The transfer extra by id — its pax-weight and active flag — if it exists. */
    public Optional<ExtraInfo> extra(UUID id) {
        return transferRef.extra(id).map(e -> new ExtraInfo(e.id(), e.paxValue(), e.active()));
    }

    private static VehicleInfo toInfo(VehicleView vehicle) {
        return new VehicleInfo(vehicle.id(), vehicle.make(), vehicle.model(), vehicle.category(), vehicle.imageId());
    }

    /** The transfers module's own view of a reference vehicle: identity, make / model / category and image. */
    public record VehicleInfo(UUID id, String make, String model, VehicleCategory category, UUID imageId) {
    }

    /** The transfers module's own view of a transfer extra: id, its pax-weight ({@code paxValue}) and active flag. */
    public record ExtraInfo(UUID id, double paxValue, boolean active) {
    }
}
