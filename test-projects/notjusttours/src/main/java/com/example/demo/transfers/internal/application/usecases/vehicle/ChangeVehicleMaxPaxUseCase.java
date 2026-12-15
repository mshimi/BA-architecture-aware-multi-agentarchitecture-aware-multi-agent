package com.example.demo.transfers.internal.application.usecases.vehicle;

import com.example.demo.shared.annotations.UseCase;
import com.example.demo.shared.domain.Result;
import com.example.demo.transfers.TransfersException;
import com.example.demo.transfers.internal.application.usecases.SupplierTransferUseCase;
import com.example.demo.transfers.internal.domain.suppliertransfer.SupplierTransfer;
import com.example.demo.transfers.internal.domain.suppliertransfer.SupplierTransferRepository;
import java.util.UUID;
import org.springframework.transaction.annotation.Transactional;

/** Changes the maximum passenger count of one of the supplier transfer's vehicles. */
@UseCase
public class ChangeVehicleMaxPaxUseCase extends SupplierTransferUseCase<ChangeVehicleMaxPaxUseCase.Command, Void> {

    public ChangeVehicleMaxPaxUseCase(SupplierTransferRepository repo) {
        super(repo);
    }

    public record Command(UUID supplierId, UUID supplierVehicleId, int maxPax) {
    }

    @Override
    @Transactional
    public Result<Void, TransfersException> execute(Command command) {
        try {
            SupplierTransfer transfer = getBySupplierId(command.supplierId());
            transfer.changeVehicleMaxPax(command.supplierVehicleId(), command.maxPax());
            save(transfer);
            return Result.success(null);
        } catch (TransfersException ex) {
            return Result.failure(ex);
        }
    }
}
