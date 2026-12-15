package com.example.demo.media.internal.application;

import com.example.demo.media.MediaPrivacy;
import com.example.demo.media.MediaType;
import com.example.demo.media.UploadMediaUseCase;
import com.example.demo.media.internal.domain.ContentDispositions;
import com.example.demo.media.internal.domain.ImageProcessor;
import com.example.demo.media.internal.domain.Media;
import com.example.demo.media.internal.domain.MediaAccess;
import com.example.demo.media.internal.domain.MediaObjectRef;
import com.example.demo.media.internal.domain.MediaOwner;
import com.example.demo.media.internal.domain.MediaRepository;
import com.example.demo.media.internal.domain.Rendition;
import com.example.demo.media.internal.domain.MediaStagingStore;
import com.example.demo.media.internal.domain.MediaStorage;
import com.example.demo.media.internal.domain.StagedUpload;
import com.example.demo.media.internal.domain.StagedUploadRepository;
import com.example.demo.media.internal.domain.StoredFile;
import com.example.demo.media.internal.domain.UploadLimits;
import com.example.demo.shared.annotations.UseCase;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import org.springframework.core.task.TaskExecutor;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import org.springframework.web.multipart.MultipartFile;

/**
 * Implements {@link UploadMediaUseCase}. Validates the upload, writes every object an image needs, saves the
 * {@link Media} row and returns.
 *
 * <p><strong>Image renditions are generated here, synchronously</strong>, so that when this method returns, all
 * four of the media's objects exist. That is an invariant the delivery path depends on: an object's key is derived
 * from the media id ({@link MediaObjectRef}), so a client that holds the id addresses
 * {@code .../{id}/medium} directly, without asking whether it is ready. Generating renditions in the background
 * would leave a window in which that URL 404s — and a CDN would then cache the 404 for longer than the window
 * itself lasted. It also costs less work overall than the background route did, since the source bytes are already
 * in hand and no longer have to be read back out of storage.
 *
 * <p>A source that cannot be decoded — corrupt, or a decompression bomb over the pixel budget — therefore fails
 * the <em>upload</em> (400) instead of yielding a media with no renditions. That is the intended trade: a media id
 * that exists but is only partly addressable is worse than a rejected upload.
 *
 * <p>{@link MediaPostProcessor}, still triggered after commit by {@link MediaRenditionTrigger}, is now a repair
 * path: it no-ops for anything this method already completed, and does real work only for media created by the
 * staged route or left half-finished by an earlier failure.
 *
 * <p>Not {@code @Transactional}: writing objects is slow and connection-free, and must not pin a pooled DB
 * connection. The only synchronous DB write is the single {@code repository.save(media)}, which Spring Data runs in
 * its own short transaction (publishing the aggregate's events atomically with the row). On any failure before that
 * save, {@link #compensate} deletes every object already written.
 */
@UseCase
class UploadMediaHandler implements UploadMediaUseCase {


    private final MediaStorage storage;
    private final MediaRepository repository;
    private final MediaStagingStore stagingStore;
    private final StagedUploadRepository stagingRepository;
    private final TaskExecutor taskExecutor;
    private final StagedUploadProcessor stagedUploadProcessor;
    private final ImageProcessor imageProcessor;
    private final UploadLimits limits;

    UploadMediaHandler(MediaStorage storage, MediaRepository repository, MediaStagingStore stagingStore,
                       StagedUploadRepository stagingRepository, TaskExecutor taskExecutor,
                       StagedUploadProcessor stagedUploadProcessor, ImageProcessor imageProcessor,
                       UploadLimits limits) {
        this.storage = storage;
        this.repository = repository;
        this.stagingStore = stagingStore;
        this.stagingRepository = stagingRepository;
        this.taskExecutor = taskExecutor;
        this.stagedUploadProcessor = stagedUploadProcessor;
        this.imageProcessor = imageProcessor;
        this.limits = limits;
    }

    @Override
    public Result execute(Command command) {
        MultipartFile file = command.file();
        String mimeType = file.getContentType();
        limits.validate(command.type(), mimeType, file.getSize());

        MediaOwner owner = new MediaOwner(command.entityType(), command.entityId());
        MediaAccess access = new MediaAccess(command.access().privacy(), command.access().owner());
        MediaPrivacy privacy = access.privacy();

        // The id is allocated up front because the storage key is derived from it — see MediaObjectRef. Nothing
        // observes the id before the row is saved, so allocating early costs nothing.
        UUID mediaId = UUID.randomUUID();

        List<String> storedKeys = new ArrayList<>();
        try {
            Media media;
            if (command.type() == MediaType.IMAGE) {
                // Buffer once (bounded by the 15 MB image cap, already enforced) and use the same array for both
                // the original and every rendition — so the source is read from the request exactly once and never
                // read back out of storage.
                byte[] source = file.getBytes();
                StoredFile original = store(new ByteArrayInputStream(source), mimeType,
                        MediaObjectRef.original(privacy, mediaId), null, storedKeys);
                media = Media.of(mediaId, MediaType.IMAGE, owner, original, access);
                addRenditions(media, source, privacy, storedKeys);
            } else {
                // Video and file: stream straight through, never buffered — a 100 MB video must not sit in heap.
                // A document also keeps the name it was uploaded under, so it downloads as itself rather than as a
                // UUID. The name goes to storage as well, since the object may later be fetched without us.
                String downloadFilename = command.type() == MediaType.FILE
                        ? ContentDispositions.sanitise(file.getOriginalFilename())
                        : null;
                media = Media.of(mediaId, command.type(), owner,
                        streamOriginal(file, mimeType, MediaObjectRef.original(privacy, mediaId),
                                downloadFilename, storedKeys),
                        access); // a video's poster is extracted after commit
                if (downloadFilename != null) {
                    media.nameForDownload(downloadFilename);
                }
            }

            // Save publishes MediaEvent.Created, which drives the video poster and the rendition repair check.
            Media saved = repository.save(media);
            return new Result(saved.id(), saved.type());
        } catch (IOException e) {
            compensate(storedKeys);
            throw new UncheckedIOException("media upload: failed to read uploaded file", e);
        } catch (RuntimeException failure) {
            compensate(storedKeys);
            throw failure;
        }
    }

    /**
     * Render and store every {@link com.example.demo.media.ImageVariant} of {@code source}, attaching each to
     * {@code media}. Runs before the row is saved, so a decode failure rolls the whole upload back through
     * {@link #compensate} rather than leaving objects behind.
     */
    private void addRenditions(Media media, byte[] source, MediaPrivacy privacy, List<String> storedKeys) {
        for (ImageProcessor.RenderedImage rendered : imageProcessor.renditions(source)) {
            StoredFile stored = store(new ByteArrayInputStream(rendered.data()), rendered.mimeType(),
                    MediaObjectRef.rendition(privacy, media.id(), rendered.variant()), null, storedKeys);
            media.addRendition(new Rendition(rendered.variant(), stored));
        }
    }

    @Override
    public UUID stageAsync(StagingCommand command) {
        MultipartFile file = command.file();
        String mimeType = file.getContentType();
        limits.validate(command.type(), mimeType, file.getSize());

        // Write the bytes to durable staging synchronously (fast, local) — this is the only work the caller waits
        // for. The move to final storage + row + renditions happen in the background.
        StoredFile staged;
        try (InputStream in = file.getInputStream()) {
            staged = stagingStore.stage(in, mimeType);
        } catch (IOException e) {
            throw new UncheckedIOException("media upload: failed to read uploaded file", e);
        }

        StagedUpload row = StagedUpload.of(
                command.mediaId(), command.entityType(), command.entityId(), command.type(),
                command.access().privacy(), command.access().owner(), staged);
        stagingRepository.save(row);

        // Kick off processing once the staging row is durably visible to the worker thread; the recovery job
        // retries it if this attempt is lost (crash / failure).
        UUID mediaId = command.mediaId();
        submitAfterCommit(() -> stagedUploadProcessor.process(mediaId));
        return mediaId;
    }

    /**
     * Hand work to the background executor, but not before the caller's transaction commits.
     *
     * <p>{@code stageAsync} exists to be called from inside a caller's {@code @Transactional} use case (the
     * caller supplies the media id so its own aggregate can reference it). The staging row then joins that
     * outer transaction and is invisible to a worker thread until it commits — submitting immediately means
     * the processor finds no row and silently returns, leaving an aggregate pointing at media that never
     * materialises. Deferring to after-commit is the same correctness rule {@code MediaRenditionTrigger}
     * follows for renditions. With no active transaction the row is already durable, so submit directly.
     */
    private void submitAfterCommit(Runnable work) {
        if (TransactionSynchronizationManager.isSynchronizationActive()) {
            TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
                @Override
                public void afterCommit() {
                    taskExecutor.execute(work);
                }
            });
        } else {
            taskExecutor.execute(work);
        }
    }

    private StoredFile streamOriginal(MultipartFile file, String mimeType, MediaObjectRef ref,
                                      String downloadFilename, List<String> storedKeys) throws IOException {
        try (InputStream in = file.getInputStream()) {
            return store(in, mimeType, ref, downloadFilename, storedKeys);
        }
    }

    /** Store one object, recording its key so {@link #compensate} can undo it if a later step fails. */
    private StoredFile store(InputStream content, String mimeType, MediaObjectRef ref, String downloadFilename,
                             List<String> storedKeys) {
        StoredFile stored = storage.store(content, mimeType, ref, downloadFilename);
        storedKeys.add(stored.storageKey());
        return stored;
    }

    private void compensate(List<String> storedKeys) {
        for (String key : storedKeys) {
            try {
                storage.delete(key);
            } catch (RuntimeException ignored) {
                // best-effort cleanup; surface the original failure
            }
        }
    }

}
