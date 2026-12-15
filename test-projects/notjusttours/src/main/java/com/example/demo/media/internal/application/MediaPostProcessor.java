package com.example.demo.media.internal.application;

import com.example.demo.media.MediaType;
import com.example.demo.media.internal.domain.ImageProcessor;
import com.example.demo.media.internal.domain.Media;
import com.example.demo.media.internal.domain.MediaObjectRef;
import com.example.demo.media.internal.domain.MediaRepository;
import com.example.demo.media.internal.domain.MediaStorage;
import com.example.demo.media.internal.domain.Rendition;
import com.example.demo.media.internal.domain.StoredFile;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

/**
 * Generates an image's derived {@link Rendition}s from its stored original — the <em>repair</em> path.
 *
 * <p>The normal upload route ({@link UploadMediaHandler#execute}) now renders renditions synchronously, because the
 * delivery contract requires that a media id existing implies all of its objects exist. So this no longer runs as
 * part of an ordinary upload: it no-ops when the media already has renditions, which after a successful upload it
 * always does. It still earns its place for three cases:
 *
 * <ul>
 *   <li>media created by the staged route, which materialises the row on a worker thread;</li>
 *   <li>rows that predate synchronous generation;</li>
 *   <li>an upload interrupted between writing objects and saving the row.</li>
 * </ul>
 *
 * <p>Idempotent: it no-ops when the media is gone, is not an image, or already has renditions — so a retry (or a
 * duplicate trigger) is harmless. Runs in its own transaction (invoked on a worker thread with no ambient
 * transaction, so {@code @Transactional} opens a fresh one). A failed run leaves the image with no renditions, which
 * is exactly the signature {@link MediaProcessingReconcileJob} looks for, so the work is retried rather than lost.
 */
@Component
class MediaPostProcessor {

    private static final Logger log = LoggerFactory.getLogger(MediaPostProcessor.class);

    private final MediaRepository repository;
    private final MediaStorage storage;
    private final ImageProcessor imageProcessor;

    MediaPostProcessor(MediaRepository repository, MediaStorage storage, ImageProcessor imageProcessor) {
        this.repository = repository;
        this.storage = storage;
        this.imageProcessor = imageProcessor;
    }

    /** Generate and persist the renditions for the (already-stored) image media, if not done yet. */
    @Transactional
    public void generateRenditions(UUID mediaId) {
        Media media = repository.findById(mediaId).orElse(null);
        if (media == null || media.type() != MediaType.IMAGE || !media.renditions().isEmpty()) {
            return; // gone, not an image, or already processed
        }

        byte[] source = readOriginal(media);
        List<String> renditionKeys = new ArrayList<>();
        try {
            for (ImageProcessor.RenderedImage rendered : imageProcessor.renditions(source)) {
                MediaObjectRef ref = MediaObjectRef.rendition(
                        media.access().privacy(), media.id(), rendered.variant());
                StoredFile stored = storage.store(
                        new ByteArrayInputStream(rendered.data()), rendered.mimeType(), ref, null);
                renditionKeys.add(stored.storageKey());
                media.addRendition(new Rendition(rendered.variant(), stored));
            }
            repository.save(media);
        } catch (RuntimeException e) {
            // Remove any rendition files written before the failure so they don't leak. The image is left with
            // no renditions, which is exactly what MediaProcessingReconcileJob looks for — it retries this.
            renditionKeys.forEach(storage::delete);
            log.error("media post-processing: rendition generation failed for {}", mediaId, e);
            throw e;
        }
    }

    private byte[] readOriginal(Media media) {
        try (InputStream in = storage.open(media.original().storageKey())) {
            return in.readAllBytes();
        } catch (IOException e) {
            throw new UncheckedIOException("media post-processing: failed to read original for " + media.id(), e);
        }
    }
}
