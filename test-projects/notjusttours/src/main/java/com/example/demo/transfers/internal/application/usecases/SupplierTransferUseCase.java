package com.example.demo.transfers.internal.application.usecases;

import com.example.demo.transfers.TransfersException;
import com.example.demo.transfers.internal.domain.suppliertransfer.SupplierTransfer;
import com.example.demo.transfers.internal.domain.suppliertransfer.SupplierTransferRepository;
import com.example.demo.shared.domain.Result;
import java.util.UUID;

/**
 * Base class for supplier-transfer write use cases. Holds the {@link SupplierTransferRepository} and provides the
 * shared load / persist plumbing so concrete use cases only implement their command logic against a loaded
 * aggregate. Failures are always a {@link TransfersException}.
 *
 * <p>The aggregate is keyed by its owning {@code supplierId} (one supplier transfer per supplier), so
 * {@link #getBySupplierId(UUID)} loads it — or throws {@link TransfersException.SupplierTransferNotFound} — and
 * {@link #existsForSupplier(UUID)} is the non-throwing existence check used before creating one.
 *
 * @param <I> the command / input type the use case accepts
 * @param <S> the value returned on success
 */
public abstract class SupplierTransferUseCase<I, S> {

    private final SupplierTransferRepository repo;

    protected SupplierTransferUseCase(SupplierTransferRepository repo) {
        this.repo = repo;
    }

    /** Run the use case against the given input, returning a success value or a {@link TransfersException}. */
    public abstract Result<S, TransfersException> execute(I input);

    /**
     * Load the supplier transfer owned by {@code supplierId}, or throw
     * {@link TransfersException.SupplierTransferNotFound} if the supplier has none.
     */
    protected SupplierTransfer getBySupplierId(UUID supplierId) {
        return repo.findBySupplierId(supplierId)
                .orElseThrow(() -> new TransfersException.SupplierTransferNotFound(supplierId));
    }

    /** Whether the given supplier already has a supplier transfer (non-throwing existence check). */
    protected boolean existsForSupplier(UUID supplierId) {
        return repo.findBySupplierId(supplierId).isPresent();
    }

    /** Persist the aggregate and return the saved instance. */
    protected SupplierTransfer save(SupplierTransfer supplierTransfer) {
        return repo.save(supplierTransfer);
    }
}
