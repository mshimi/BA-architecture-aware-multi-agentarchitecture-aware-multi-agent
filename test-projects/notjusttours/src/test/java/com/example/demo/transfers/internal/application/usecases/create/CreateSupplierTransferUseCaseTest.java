package com.example.demo.transfers.internal.application.usecases.create;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.example.demo.shared.domain.Result;
import com.example.demo.shared.domain.money.Currency;
import com.example.demo.transfers.TransfersException;
import com.example.demo.transfers.internal.domain.suppliertransfer.CancellationPolicy;
import com.example.demo.transfers.internal.infrastructure.external.SupplierGateway;
import java.util.UUID;
import org.junit.jupiter.api.Test;

/**
 * Creating a supplier's one-and-only transfer. The uniqueness guard matters because {@code findBySupplierId}
 * assumes at most one row: a second row for the same supplier does not merely duplicate data, it makes
 * <em>every</em> subsequent load for that supplier throw — the whole transfers API for them 500s until manual
 * row surgery (review finding A1).
 */
class CreateSupplierTransferUseCaseTest {

    private final InMemorySupplierTransfers transfers = new InMemorySupplierTransfers();
    private final SupplierGateway suppliers = mock(SupplierGateway.class);
    private final CreateSupplierTransferUseCase create = new CreateSupplierTransferUseCase(transfers, suppliers);

    private final UUID supplierId = UUID.randomUUID();

    private CreateSupplierTransferUseCase.Command command() {
        return new CreateSupplierTransferUseCase.Command(
                supplierId, CancellationPolicy.defaults(), 365, 48, Currency.USD);
    }

    @Test
    void anEligibleSupplierGetsExactlyOneTransfer() {
        when(suppliers.isActiveTransferSupplier(supplierId)).thenReturn(true);

        Result<Void, TransfersException> result = create.execute(command());

        assertThat(result.isSuccess()).isTrue();
        assertThat(transfers.findBySupplierId(supplierId)).isPresent();
        assertThat(transfers.count()).isEqualTo(1);
    }

    @Test
    void aSupplierWhoDoesNotOfferTransfersIsRefused() {
        // The supplier module is the authority on who provides the service; creating a transfer for a
        // non-provider would put a bookable product behind a supplier who never agreed to operate it.
        when(suppliers.isActiveTransferSupplier(supplierId)).thenReturn(false);

        Result<Void, TransfersException> result = create.execute(command());

        assertThat(result.isFailure()).isTrue();
        result.fold(success -> null, failure ->
                assertThat(failure).isInstanceOf(TransfersException.SupplierNotEligible.class));
        assertThat(transfers.findBySupplierId(supplierId)).isEmpty();
    }

    @Test
    void aSecondCreateForTheSameSupplierIsRefusedSequentially() {
        // The guard is check-then-act (documented defect A1): it protects the sequential double-submit shown
        // here, but two CONCURRENT creates both pass existsForSupplier before either saves — only the DB
        // unique on supplier_id can stop that. This test pins the guard's sequential contract; it cannot and
        // does not claim race safety.
        when(suppliers.isActiveTransferSupplier(supplierId)).thenReturn(true);
        create.execute(command());

        Result<Void, TransfersException> second = create.execute(command());

        assertThat(second.isFailure()).isTrue();
        second.fold(success -> null, failure ->
                assertThat(failure).isInstanceOf(TransfersException.SupplierTransferAlreadyExists.class));
        assertThat(transfers.count()).isEqualTo(1);
    }

    @Test
    void eachSupplierGetsTheirOwnTransfer() {
        UUID otherSupplier = UUID.randomUUID();
        when(suppliers.isActiveTransferSupplier(supplierId)).thenReturn(true);
        when(suppliers.isActiveTransferSupplier(otherSupplier)).thenReturn(true);

        create.execute(command());
        Result<Void, TransfersException> other = create.execute(new CreateSupplierTransferUseCase.Command(
                otherSupplier, CancellationPolicy.defaults(), 180, 24, Currency.EUR));

        assertThat(other.isSuccess()).isTrue();
        assertThat(transfers.count()).isEqualTo(2);
    }

    @Test
    void theEligibilityCheckRunsBeforeTheUniquenessCheck() {
        // An ineligible supplier gets SupplierNotEligible even if a transfer somehow already exists —
        // eligibility is the outer gate, so error messages stay truthful about the primary problem.
        when(suppliers.isActiveTransferSupplier(supplierId)).thenReturn(true);
        create.execute(command());
        when(suppliers.isActiveTransferSupplier(supplierId)).thenReturn(false); // supplier suspended since

        Result<Void, TransfersException> result = create.execute(command());

        result.fold(success -> null, failure ->
                assertThat(failure).isInstanceOf(TransfersException.SupplierNotEligible.class));
        assertThat(result.isFailure()).isTrue();
    }
}
