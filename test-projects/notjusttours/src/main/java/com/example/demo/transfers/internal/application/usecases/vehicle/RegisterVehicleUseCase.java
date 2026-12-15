package com.example.demo.transfers.internal.application.usecases.vehicle;

import com.example.demo.shared.annotations.UseCase;
import com.example.demo.shared.domain.Result;
import com.example.demo.transfers.TransfersException;
import com.example.demo.transfers.internal.application.usecases.SupplierTransferUseCase;
import com.example.demo.transfers.internal.domain.suppliertransfer.SupplierTransfer;
import com.example.demo.transfers.internal.domain.suppliertransfer.SupplierTransferRepository;
import com.example.demo.transfers.internal.domain.vehicle.VehicleFeatures;
import com.example.demo.transfers.internal.infrastructure.external.TransferRefGateway;
import java.util.UUID;
import org.springframework.transaction.annotation.Transactional;

/** Registers a new (draft) vehicle on the supplier's transfer — the reference vehicle must be valid and active. */
@UseCase
public class RegisterVehicleUseCase extends SupplierTransferUseCase<RegisterVehicleUseCase.Command, Void> {

    private final TransferRefGateway transferRef;

    public RegisterVehicleUseCase(SupplierTransferRepository repo, TransferRefGateway transferRef) {
        super(repo);
        this.transferRef = transferRef;
    }

    public record Command(UUID supplierId, UUID vehicleId, int maxPax, VehicleFeatures features) {
    }

    @Override
    @Transactional
    public Result<Void, TransfersException> execute(Command command) {
        try {
            SupplierTransfer transfer = getBySupplierId(command.supplierId());
            transfer.registerVehicle(command.vehicleId(), command.maxPax(), command.features(),
                    id -> transferRef.activeVehicle(id).isPresent());
            save(transfer);
            return Result.success(null);
        } catch (TransfersException ex) {
            return Result.failure(ex);
        }
    }
}
