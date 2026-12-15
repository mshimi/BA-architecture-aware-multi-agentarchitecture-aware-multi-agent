package com.example.demo.transfers.internal.application.usecases.config;

import com.example.demo.shared.annotations.UseCase;
import com.example.demo.shared.domain.Result;
import com.example.demo.shared.domain.money.Currency;
import com.example.demo.transfers.TransfersException;
import com.example.demo.transfers.internal.application.usecases.SupplierTransferUseCase;
import com.example.demo.transfers.internal.domain.suppliertransfer.CancellationPolicy;
import com.example.demo.transfers.internal.domain.suppliertransfer.SupplierTransfer;
import com.example.demo.transfers.internal.domain.suppliertransfer.SupplierTransferRepository;
import java.util.UUID;
import org.springframework.transaction.annotation.Transactional;

/**
 * Updates the supplier transfer's booking rules (cancellation policy, horizon, release window, currency).
 * Changing the currency removes all trips (their prices were quoted in the old currency).
 */
@UseCase
public class UpdateConfigurationUseCase extends SupplierTransferUseCase<UpdateConfigurationUseCase.Command, Void> {

    public UpdateConfigurationUseCase(SupplierTransferRepository repo) {
        super(repo);
    }

    public record Command(UUID supplierId, CancellationPolicy cancellationPolicy, int horizonDays, int releaseHours,
                          Currency currency) {
    }

    @Override
    @Transactional
    public Result<Void, TransfersException> execute(Command command) {
        try {
            SupplierTransfer transfer = getBySupplierId(command.supplierId());
            transfer.updateConfiguration(
                    command.cancellationPolicy(), command.horizonDays(), command.releaseHours(), command.currency());
            save(transfer);
            return Result.success(null);
        } catch (TransfersException ex) {
            return Result.failure(ex);
        }
    }
}
