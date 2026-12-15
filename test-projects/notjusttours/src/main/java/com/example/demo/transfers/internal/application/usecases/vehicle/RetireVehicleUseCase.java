package com.example.demo.transfers.internal.application.usecases.vehicle;

import com.example.demo.shared.annotations.UseCase;
import com.example.demo.shared.domain.Result;
import com.example.demo.transfers.TransfersException;
import com.example.demo.transfers.internal.application.usecases.SupplierTransferUseCase;
import com.example.demo.transfers.internal.domain.suppliertransfer.SupplierTransfer;
import com.example.demo.transfers.internal.domain.suppliertransfer.SupplierTransferRepository;
import java.util.UUID;
import org.springframework.transaction.annotation.Transactional;

/** Retires one of the supplier transfer's vehicles (the "removal" — cascading its trips to removed). */
@UseCase
public class RetireVehicleUseCase extends SupplierTransferUseCase<RetireVehicleUseCase.Command, Void> {

    public RetireVehicleUseCase(SupplierTransferRepository repo) {
        super(repo);
    }

    public record Command(UUID supplierId, UUID supplierVehicleId) {
    }

    @Override
    @Transactional
    public Result<Void, TransfersException> execute(Command command) {
        try {
            SupplierTransfer transfer = getBySupplierId(command.supplierId());
            transfer.retireVehicle(command.supplierVehicleId());
            save(transfer);
            return Result.success(null);
        } catch (TransfersException ex) {
            return Result.failure(ex);
        }
    }
}
