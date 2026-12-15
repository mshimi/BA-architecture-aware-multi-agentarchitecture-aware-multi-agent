package com.example.demo.transfers.internal.application.usecases.vehicle;

import com.example.demo.shared.annotations.UseCase;
import com.example.demo.shared.domain.Result;
import com.example.demo.transfers.TransfersException;
import com.example.demo.transfers.internal.application.usecases.SupplierTransferUseCase;
import com.example.demo.transfers.internal.domain.suppliertransfer.SupplierTransfer;
import com.example.demo.transfers.internal.domain.suppliertransfer.SupplierTransferRepository;
import com.example.demo.transfers.internal.domain.vehicle.VehicleFeatures;
import java.util.UUID;
import org.springframework.transaction.annotation.Transactional;

/** Replaces the features / amenities of one of the supplier transfer's vehicles. */
@UseCase
public class UpdateVehicleFeaturesUseCase extends SupplierTransferUseCase<UpdateVehicleFeaturesUseCase.Command, Void> {

    public UpdateVehicleFeaturesUseCase(SupplierTransferRepository repo) {
        super(repo);
    }

    public record Command(UUID supplierId, UUID supplierVehicleId, VehicleFeatures features) {
    }

    @Override
    @Transactional
    public Result<Void, TransfersException> execute(Command command) {
        try {
            SupplierTransfer transfer = getBySupplierId(command.supplierId());
            transfer.updateVehicleFeatures(command.supplierVehicleId(), command.features());
            save(transfer);
            return Result.success(null);
        } catch (TransfersException ex) {
            return Result.failure(ex);
        }
    }
}
