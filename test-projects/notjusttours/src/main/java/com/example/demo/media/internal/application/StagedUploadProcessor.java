package com.example.demo.media.internal.application;

import com.example.demo.media.MediaPrivacy;
import com.example.demo.media.internal.domain.Media;
import com.example.demo.media.internal.domain.MediaAccess;
import com.example.demo.media.internal.domain.MediaObjectRef;
import com.example.demo.media.internal.domain.MediaOwner;
import com.example.demo.media.internal.domain.MediaRepository;
import com.example.demo.media.internal.domain.MediaStagingStore;
import com.example.demo.media.internal.domain.MediaStorage;
import com.example.demo.media.internal.domain.StagedUpload;
import com.example.demo.media.internal.domain.StagedUploadRepository;
import com.example.demo.media.internal.domain.StoredFile;
import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * Materialises a {@link StagedUpload} into a real {@link Media}: read the staged bytes, store them in the final
 * {@link MediaStorage}, create the {@code Media} row (which publishes {@code MediaEvent.Created} → renditions),
 * then clean up the staging row and bytes.
 *
 * <p>Safe to run more than once (background trigger + recovery job both call it): it no-ops if the staged record
 * is gone, and if the {@code Media} already exists (a prior partial run) it just cleans up the staging. On
 * failure the staging row and bytes are left in place so the recovery job can retry — the image is never lost.
 */
@Component
class StagedUploadProcessor {

    private static final Logger log = LoggerFactory.getLogger(StagedUploadProcessor.class);

    private final StagedUploadRepository stagingRepository;
    private final MediaStagingStore stagingStore;
    private final MediaStorage finalStore;
    private final MediaRepository mediaRepository;
    private final TransactionTemplate transactionTemplate;

    StagedUploadProcessor(StagedUploadRepository stagingRepository, MediaStagingStore stagingStore,
                          MediaStorage finalStore, MediaRepository mediaRepository,
                          PlatformTransactionManager transactionManager) {
        this.stagingRepository = stagingRepository;
        this.stagingStore = stagingStore;
        this.finalStore = finalStore;
        this.mediaRepository = mediaRepository;
        this.transactionTemplate = new TransactionTemplate(transactionManager);
    }

    /** Process the staged upload for {@code mediaId}, if it still needs it. */
    void process(UUID mediaId) {
        StagedUpload staged = stagingRepository.findById(mediaId).orElse(null);
        if (staged == null) {
            return; // already processed (or never staged)
        }
        if (mediaRepository.findById(mediaId).isPresent()) {
            cleanUp(staged); // a previous run created the media but didn't finish cleaning up
            return;
        }

        // Copy the durable staged bytes into the final store. If this throws, the staging row + bytes remain and
        // the recovery job will retry; a partial final-store write is left to the media orphan sweep.
        StoredFile original = storeFinal(staged);

        Media media = Media.of(mediaId, staged.type(),
                new MediaOwner(staged.entityType(), staged.entityId()), original, accessFor(staged));

        // Create the row and drop the staging row atomically. Media.save publishes MediaEvent.Created, so the
        // after-commit rendition trigger fires once this commits.
        transactionTemplate.executeWithoutResult(status -> {
            mediaRepository.save(media);
            stagingRepository.deleteById(mediaId);
        });

        // The bytes are now durably in the final store and the row is committed; drop the staged copy.
        stagingStore.delete(staged.staged().storageKey());
    }

    private StoredFile storeFinal(StagedUpload staged) {
        try (InputStream in = stagingStore.open(staged.staged().storageKey())) {
            // The staging row already carries the media id the owning aggregate references, so the final key is
            // known without allocating anything.
            return finalStore.store(in, staged.staged().mimeType(),
                    MediaObjectRef.original(staged.privacy(), staged.id()), null);
        } catch (IOException e) {
            throw new UncheckedIOException("media staging: failed to read staged bytes for " + staged.id(), e);
        }
    }

    private void cleanUp(StagedUpload staged) {
        stagingRepository.deleteById(staged.id());
        try {
            stagingStore.delete(staged.staged().storageKey());
        } catch (RuntimeException e) {
            log.warn("media staging: failed to delete staged bytes for {}", staged.id(), e);
        }
    }

    private static MediaAccess accessFor(StagedUpload staged) {
        return staged.privacy() == MediaPrivacy.PUBLIC
                ? MediaAccess.publicAccess()
                : MediaAccess.privateTo(staged.ownerUserId());
    }
}
