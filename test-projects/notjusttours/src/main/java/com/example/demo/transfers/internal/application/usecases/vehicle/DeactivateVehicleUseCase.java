package com.example.demo.transfers.internal.application.usecases.vehicle;

import com.example.demo.shared.annotations.UseCase;
import com.example.demo.shared.domain.Result;
import com.example.demo.transfers.TransfersException;
import com.example.demo.transfers.internal.application.usecases.SupplierTransferUseCase;
import com.example.demo.transfers.internal.domain.suppliertransfer.SupplierTransfer;
import com.example.demo.transfers.internal.domain.suppliertransfer.SupplierTransferRepository;
import java.util.UUID;
import org.springframework.transaction.annotation.Transactional;

/** Deactivates one of the supplier transfer's vehicles (cascading its active trips to inactive). */
@UseCase
public class DeactivateVehicleUseCase extends SupplierTransferUseCase<DeactivateVehicleUseCase.Command, Void> {

    public DeactivateVehicleUseCase(SupplierTransferRepository repo) {
        super(repo);
    }

    public record Command(UUID supplierId, UUID supplierVehicleId) {
    }

    @Override
    @Transactional
    public Result<Void, TransfersException> execute(Command command) {
        try {
            SupplierTransfer transfer = getBySupplierId(command.supplierId());
            transfer.deactivateVehicle(command.supplierVehicleId());
            save(transfer);
            return Result.success(null);
        } catch (TransfersException ex) {
            return Result.failure(ex);
        }
    }
}
