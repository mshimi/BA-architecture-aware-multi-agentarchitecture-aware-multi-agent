package com.example.demo.media.internal.application;

import com.example.demo.media.DirectUploadUseCase;
import com.example.demo.media.MediaPrivacy;
import com.example.demo.media.MediaType;
import com.example.demo.media.UploadMediaUseCase;
import com.example.demo.media.internal.domain.ContentDispositions;
import com.example.demo.media.internal.domain.ContentSignatures;
import com.example.demo.media.internal.domain.Media;
import com.example.demo.media.internal.domain.MediaAccess;
import com.example.demo.media.internal.domain.MediaObjectRef;
import com.example.demo.media.internal.domain.MediaObjectUrls;
import com.example.demo.media.internal.domain.MediaOwner;
import com.example.demo.media.internal.domain.MediaRepository;
import com.example.demo.media.internal.domain.MediaStagingStore;
import com.example.demo.media.internal.domain.MediaStorage;
import com.example.demo.media.internal.domain.StagedUpload;
import com.example.demo.media.internal.domain.StagedUploadRepository;
import com.example.demo.media.internal.domain.StoredFile;
import com.example.demo.media.internal.domain.UploadLimits;
import com.example.demo.shared.annotations.UseCase;
import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Implements {@link DirectUploadUseCase}.
 *
 * <p>The shape that matters is where the bytes land <em>first</em>. They go to a private staging key, never to the
 * address the media will eventually have. Signing a URL straight to the final key would mean the client's bytes
 * were publicly readable at their real, permanent URL from the moment they arrived — before anything had looked at
 * them, under a content type of the uploader's choosing, on our own domain. Verify, then publish.
 *
 * <p>Reuses the {@link StagedUpload} pipeline that already existed for the fire-and-forget upload path: a staging
 * row records what was promised, and {@link StagedUploadRecoveryJob} is the safety net for anything interrupted
 * between verification and the media row being written.
 */
@UseCase
class DirectUploadHandler implements DirectUploadUseCase {

    private static final Logger log = LoggerFactory.getLogger(DirectUploadHandler.class);

    private final MediaObjectUrls objectUrls;
    private final MediaStorage storage;
    private final MediaStagingStore stagingStore;
    private final MediaRepository repository;
    private final StagedUploadRepository stagingRepository;
    private final UploadLimits limits;

    DirectUploadHandler(MediaObjectUrls objectUrls, MediaStorage storage, MediaStagingStore stagingStore,
                        MediaRepository repository, StagedUploadRepository stagingRepository, UploadLimits limits) {
        this.objectUrls = objectUrls;
        this.storage = storage;
        this.stagingStore = stagingStore;
        this.repository = repository;
        this.stagingRepository = stagingRepository;
        this.limits = limits;
    }

    @Override
    public Target begin(BeginCommand command) {
        limits.validate(command.type(), command.mimeType(), command.sizeBytes());

        UUID mediaId = UUID.randomUUID();
        String stagingKey = stagingStore.keyFor(mediaId);

        MediaObjectUrls.UploadTarget target = objectUrls.uploadTarget(stagingKey, command.mimeType())
                .orElseThrow(() -> new IllegalStateException(
                        "direct upload is not available: this deployment has no object storage configured"));

        // Record what was promised before handing out the URL. Without the row, a client that uploads and then
        // never completes leaves an object nothing knows about — the lifecycle rule would still remove it, but
        // there would be no way to tell an abandoned upload from a bug.
        MediaPrivacy privacy = command.access().privacy();
        stagingRepository.save(StagedUpload.of(mediaId, command.entityType(), command.entityId(), command.type(),
                privacy, command.access().owner(),
                new StoredFile(stagingKey, command.mimeType(), command.sizeBytes()),
                command.type() == MediaType.FILE ? ContentDispositions.sanitise(command.filename()) : null));

        return new Target(mediaId, target.url(), target.method(), target.headers(), target.expiresAt());
    }

    @Override
    public UploadMediaUseCase.Result complete(CompleteCommand command) {
        UUID mediaId = command.mediaId();
        StagedUpload staged = stagingRepository.findById(mediaId)
                .orElseThrow(() -> new IllegalArgumentException("no upload was begun for " + mediaId));

        if (repository.findById(mediaId).isPresent()) {
            return existing(mediaId); // already completed — completing twice is not an error
        }

        String stagingKey = staged.staged().storageKey();
        String declaredMime = staged.staged().mimeType();

        // What storage actually holds, not what the client said it would send. Everything from here is checked
        // against this rather than against the request.
        MediaStorage.ObjectStat stat = storage.stat(stagingKey)
                .orElseThrow(() -> new IllegalArgumentException(
                        "nothing was uploaded for " + mediaId + " (or it has already expired)"));

        try {
            limits.validateSize(staged.type(), stat.sizeBytes());
            requireDeclaredFormat(stagingKey, declaredMime);
        } catch (RuntimeException rejected) {
            // Refused bytes do not get to linger at a private key waiting for the lifecycle rule.
            discard(mediaId, stagingKey);
            throw rejected;
        }

        MediaPrivacy privacy = staged.privacy();
        String downloadFilename = staged.type() == MediaType.FILE
                ? ContentDispositions.sanitise(staged.filename())
                : null;

        StoredFile original = storage.ingestStaged(stagingKey,
                MediaObjectRef.original(privacy, mediaId), declaredMime, downloadFilename);

        Media media = Media.of(mediaId, staged.type(),
                new MediaOwner(staged.entityType(), staged.entityId()), original, accessFor(staged));
        if (downloadFilename != null) {
            media.nameForDownload(downloadFilename);
        }

        // Saving publishes MediaEvent.Created, which drives renditions for an image and the poster for a video —
        // both of which read the object from storage, so neither needs the bytes to have come through here.
        Media saved = repository.save(media);
        stagingRepository.deleteById(mediaId);
        stagingStore.delete(stagingKey);

        return new UploadMediaUseCase.Result(saved.id(), saved.type());
    }

    /**
     * Check the object really is the format it was uploaded as.
     *
     * <p>The content type on a direct upload is a claim the client made and storage recorded verbatim — nothing
     * inspected the bytes. Publishing an archive as {@code image/jpeg} from our own domain, at a permanent CDN
     * address, is the outcome this prevents.
     */
    private void requireDeclaredFormat(String stagingKey, String declaredMime) {
        byte[] head = readHead(stagingKey);
        if (!ContentSignatures.matches(declaredMime, head)) {
            throw new IllegalArgumentException(
                    "The uploaded file is not a valid " + declaredMime + " — its content does not match its type");
        }
    }

    private byte[] readHead(String stagingKey) {
        try (InputStream in = stagingStore.open(stagingKey)) {
            return in.readNBytes(ContentSignatures.PROBE_BYTES);
        } catch (IOException e) {
            throw new UncheckedIOException("direct upload: failed to read the staged object " + stagingKey, e);
        }
    }

    private void discard(UUID mediaId, String stagingKey) {
        stagingRepository.deleteById(mediaId);
        try {
            stagingStore.delete(stagingKey);
        } catch (RuntimeException e) {
            log.warn("direct upload: failed to delete the rejected staged object for {}", mediaId, e);
        }
    }

    private UploadMediaUseCase.Result existing(UUID mediaId) {
        return repository.findById(mediaId)
                .map(m -> new UploadMediaUseCase.Result(m.id(), m.type()))
                .orElseThrow();
    }

    private static MediaAccess accessFor(StagedUpload staged) {
        return staged.privacy() == MediaPrivacy.PUBLIC
                ? MediaAccess.publicAccess()
                : MediaAccess.privateTo(staged.ownerUserId());
    }
}
