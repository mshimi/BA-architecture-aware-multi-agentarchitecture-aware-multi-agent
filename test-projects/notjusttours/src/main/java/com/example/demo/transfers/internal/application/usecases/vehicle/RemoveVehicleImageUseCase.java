package com.example.demo.transfers.internal.application.usecases.vehicle;

import com.example.demo.media.MediaEvent;
import com.example.demo.shared.annotations.UseCase;
import com.example.demo.shared.domain.Result;
import com.example.demo.transfers.TransfersException;
import com.example.demo.transfers.internal.application.usecases.SupplierTransferUseCase;
import com.example.demo.transfers.internal.domain.suppliertransfer.SupplierTransfer;
import com.example.demo.transfers.internal.domain.suppliertransfer.SupplierTransferRepository;
import java.util.UUID;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.transaction.annotation.Transactional;

/**
 * Drops the photo of one of the supplier transfer's vehicles; the removed image is deleted asynchronously by
 * publishing a {@link MediaEvent.DeleteRequested} the media module listens for.
 */
@UseCase
public class RemoveVehicleImageUseCase extends SupplierTransferUseCase<RemoveVehicleImageUseCase.Command, Void> {

    private final ApplicationEventPublisher events;

    public RemoveVehicleImageUseCase(SupplierTransferRepository repo, ApplicationEventPublisher events) {
        super(repo);
        this.events = events;
    }

    public record Command(UUID supplierId, UUID supplierVehicleId) {
    }

    @Override
    @Transactional
    public Result<Void, TransfersException> execute(Command command) {
        try {
            SupplierTransfer transfer = getBySupplierId(command.supplierId());
            UUID displaced = transfer.removeVehicleImage(command.supplierVehicleId());
            save(transfer);
            if (displaced != null) {
                events.publishEvent(new MediaEvent.DeleteRequested.ById(displaced.toString()));
            }
            return Result.success(null);
        } catch (TransfersException ex) {
            return Result.failure(ex);
        }
    }
}
