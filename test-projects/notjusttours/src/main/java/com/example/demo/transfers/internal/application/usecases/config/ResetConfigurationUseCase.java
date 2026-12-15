package com.example.demo.transfers.internal.application.usecases.config;

import com.example.demo.shared.annotations.UseCase;
import com.example.demo.shared.domain.Result;
import com.example.demo.transfers.TransfersException;
import com.example.demo.transfers.internal.application.usecases.SupplierTransferUseCase;
import com.example.demo.transfers.internal.domain.suppliertransfer.SupplierTransfer;
import com.example.demo.transfers.internal.domain.suppliertransfer.SupplierTransferRepository;
import java.util.UUID;
import org.springframework.transaction.annotation.Transactional;

/** Resets the supplier transfer's configuration to the supplier defaults. */
@UseCase
public class ResetConfigurationUseCase extends SupplierTransferUseCase<ResetConfigurationUseCase.Command, Void> {

    public ResetConfigurationUseCase(SupplierTransferRepository repo) {
        super(repo);
    }

    public record Command(UUID supplierId) {
    }

    @Override
    @Transactional
    public Result<Void, TransfersException> execute(Command command) {
        try {
            SupplierTransfer transfer = getBySupplierId(command.supplierId());
            transfer.resetConfiguration();
            save(transfer);
            return Result.success(null);
        } catch (TransfersException ex) {
            return Result.failure(ex);
        }
    }
}
