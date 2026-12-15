package com.example.demo.supplier.internal.application;

import com.example.demo.media.MediaEvent;
import com.example.demo.media.MediaType;
import com.example.demo.media.UploadMediaUseCase;
import java.util.UUID;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Component;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.web.multipart.MultipartFile;

/**
 * Logo handling for suppliers, the app's media flow: an image is <em>uploaded</em> synchronously through
 * {@link UploadMediaUseCase} (returning the new media id to store on the aggregate), and an old/removed
 * image is deleted asynchronously by publishing a {@link MediaEvent.DeleteRequested} the media module
 * listens for.
 *
 * <p>The upload is a non-transactional side effect (the stored file outlives a rollback of the surrounding
 * supplier transaction), so {@link #upload} registers a compensation: if the transaction it runs in rolls
 * back — e.g. the register slug race (F3) — the just-uploaded media is delete-requested instead of leaking
 * as an unreferenced orphan the disabled sweepers would never reclaim (F4). The delete request is published
 * from a fresh committed transaction because the module-listener flow only fires after a commit.
 */
@Component
class SupplierLogos {

    private static final String ENTITY_TYPE = "supplier";

    private final UploadMediaUseCase uploadMedia;
    private final ApplicationEventPublisher events;
    private final TransactionTemplate compensationTx;

    SupplierLogos(UploadMediaUseCase uploadMedia, ApplicationEventPublisher events,
                  PlatformTransactionManager transactionManager) {
        this.uploadMedia = uploadMedia;
        this.events = events;
        this.compensationTx = new TransactionTemplate(transactionManager);
        this.compensationTx.setPropagationBehavior(TransactionDefinition.PROPAGATION_REQUIRES_NEW);
    }

    static boolean isPresent(MultipartFile file) {
        return file != null && !file.isEmpty();
    }

    /** Upload a logo owned by the supplier; returns the new media id. Compensated on rollback (F4). */
    UUID upload(UUID supplierId, MultipartFile file) {
        UUID mediaId = uploadMedia.execute(UploadMediaUseCase.Command.builder()
                .entityType(ENTITY_TYPE)
                .entityId(supplierId.toString())
                .type(MediaType.IMAGE)
                .access(UploadMediaUseCase.MediaAccessInput.publicAccess())
                .file(file)
                .build()).mediaId();
        discardOnRollback(mediaId);
        return mediaId;
    }

    /** Ask the media module to delete a (no-longer-referenced) image, if there is one. */
    void requestDelete(UUID mediaId) {
        if (mediaId != null) {
            events.publishEvent(new MediaEvent.DeleteRequested.ById(mediaId.toString()));
        }
    }

    private void discardOnRollback(UUID mediaId) {
        if (!TransactionSynchronizationManager.isSynchronizationActive()) {
            return; // no surrounding transaction to roll back (test slice) — nothing to compensate
        }
        TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
            @Override
            public void afterCompletion(int status) {
                if (status == TransactionSynchronization.STATUS_ROLLED_BACK) {
                    // We are outside any transaction here; the delete-request flow needs a commit to fire.
                    compensationTx.executeWithoutResult(tx -> requestDelete(mediaId));
                }
            }
        });
    }
}
