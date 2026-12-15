package com.example.demo.transfers.internal.application.usecases.vehicle;

import com.example.demo.media.MediaEvent;
import com.example.demo.media.MediaType;
import com.example.demo.media.UploadMediaUseCase;
import com.example.demo.shared.annotations.UseCase;
import com.example.demo.shared.domain.Result;
import com.example.demo.transfers.TransfersException;
import com.example.demo.transfers.internal.application.usecases.SupplierTransferUseCase;
import com.example.demo.transfers.internal.domain.suppliertransfer.SupplierTransfer;
import com.example.demo.transfers.internal.domain.suppliertransfer.SupplierTransferRepository;
import java.util.UUID;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

/**
 * Attaches (or replaces) the photo of one of the supplier transfer's vehicles: the image is uploaded
 * synchronously through {@link UploadMediaUseCase}, then any displaced image is deleted asynchronously by
 * publishing a {@link MediaEvent.DeleteRequested} the media module listens for.
 */
@UseCase
public class AssignVehicleImageUseCase extends SupplierTransferUseCase<AssignVehicleImageUseCase.Command, Void> {

    /** Owner type recorded on media uploaded for a supplier vehicle. */
    private static final String ENTITY_TYPE = "supplier_vehicle";

    private final UploadMediaUseCase uploadMedia;
    private final ApplicationEventPublisher events;

    public AssignVehicleImageUseCase(
            SupplierTransferRepository repo, UploadMediaUseCase uploadMedia, ApplicationEventPublisher events) {
        super(repo);
        this.uploadMedia = uploadMedia;
        this.events = events;
    }

    public record Command(UUID supplierId, UUID supplierVehicleId, MultipartFile image) {
    }

    @Override
    @Transactional
    public Result<Void, TransfersException> execute(Command command) {
        try {
            SupplierTransfer transfer = getBySupplierId(command.supplierId());
            UUID imageId = uploadMedia.execute(UploadMediaUseCase.Command.builder()
                    .entityType(ENTITY_TYPE)
                    .entityId(command.supplierVehicleId().toString())
                    .type(MediaType.IMAGE)
                    .access(UploadMediaUseCase.MediaAccessInput.publicAccess())
                    .file(command.image())
                    .build()).mediaId();
            UUID displaced = transfer.assignVehicleImage(command.supplierVehicleId(), imageId);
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
