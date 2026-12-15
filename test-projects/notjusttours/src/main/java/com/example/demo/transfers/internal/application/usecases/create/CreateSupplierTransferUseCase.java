package com.example.demo.transfers.internal.application.usecases.create;

import com.example.demo.shared.annotations.UseCase;
import com.example.demo.shared.domain.Result;
import com.example.demo.shared.domain.money.Currency;
import com.example.demo.transfers.TransfersException;
import com.example.demo.transfers.internal.application.usecases.SupplierTransferUseCase;
import com.example.demo.transfers.internal.domain.suppliertransfer.CancellationPolicy;
import com.example.demo.transfers.internal.domain.suppliertransfer.SupplierTransfer;
import com.example.demo.transfers.internal.domain.suppliertransfer.SupplierTransferRepository;
import com.example.demo.transfers.internal.infrastructure.external.SupplierGateway;
import java.util.UUID;
import org.springframework.transaction.annotation.Transactional;

/**
 * Creates a new supplier transfer for a supplier — seeded with the given booking rules and empty trips /
 * vehicles (via {@link SupplierTransfer#create}). The supplier must be an active provider of the transfers
 * service and must not already have one (a supplier has at most one supplier transfer). Runs in one transaction;
 * any {@link TransfersException} is returned as a failure.
 */
@UseCase
public class CreateSupplierTransferUseCase extends SupplierTransferUseCase<CreateSupplierTransferUseCase.Command, Void> {

    private final SupplierGateway suppliers;

    public CreateSupplierTransferUseCase(SupplierTransferRepository repo, SupplierGateway suppliers) {
        super(repo);
        this.suppliers = suppliers;
    }

    public record Command(UUID supplierId, CancellationPolicy cancellationPolicy, int horizonDays, int releaseHours,
                          Currency currency) {
    }

    @Override
    @Transactional
    public Result<Void, TransfersException> execute(Command command) {
        try {
            if (!suppliers.isActiveTransferSupplier(command.supplierId())) {
                return Result.failure(new TransfersException.SupplierNotEligible(command.supplierId()));
            }
            if (existsForSupplier(command.supplierId())) {
                return Result.failure(new TransfersException.SupplierTransferAlreadyExists(command.supplierId()));
            }
            save(SupplierTransfer.create(command.supplierId(), command.cancellationPolicy(), command.horizonDays(),
                    command.releaseHours(), command.currency()));
            return Result.success(null);
        } catch (TransfersException ex) {
            return Result.failure(ex);
        }
    }
}
