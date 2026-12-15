package com.example.demo.media.internal.application;

import com.example.demo.media.MediaType;
import com.example.demo.media.internal.domain.Media;
import com.example.demo.media.internal.domain.MediaObjectRef;
import com.example.demo.media.internal.domain.MediaOwner;
import com.example.demo.media.internal.domain.MediaRepository;
import com.example.demo.media.internal.domain.MediaStorage;
import com.example.demo.media.internal.domain.StoredFile;
import com.example.demo.media.internal.domain.VideoPosterExtractor;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.nio.channels.SeekableByteChannel;
import java.io.UncheckedIOException;
import java.util.Optional;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

/**
 * The off-request part of a <em>video</em> upload: re-read the stored original, extract a still-frame poster and
 * persist it as a normal image {@link Media} owned by the video ({@link Media#POSTER_OWNER_TYPE}), then link it
 * onto the video. Run on a background thread by {@link VideoPosterTrigger} once the video row is committed — the
 * exact mirror of {@link MediaPostProcessor} for images.
 *
 * <p>Because the poster is a real image {@code Media}, its own {@code MediaEvent.Created} drives rendition
 * generation, so the cover gets thumbnail/medium/large sizes for free.
 *
 * <p>Idempotent: no-ops when the media is gone, is not a video, or already has a poster — so a retry or a
 * duplicate trigger is harmless. Extraction is best-effort; a video whose frame can't be decoded simply keeps no
 * poster (the cover endpoint 404s and the frontend shows a placeholder).
 */
@Component
class VideoPosterProcessor {

    private static final Logger log = LoggerFactory.getLogger(VideoPosterProcessor.class);

    private final MediaRepository repository;
    private final MediaStorage storage;
    private final VideoPosterExtractor posterExtractor;

    VideoPosterProcessor(MediaRepository repository, MediaStorage storage, VideoPosterExtractor posterExtractor) {
        this.repository = repository;
        this.storage = storage;
        this.posterExtractor = posterExtractor;
    }

    /** Generate, store and link the poster for the (already-stored) video media, if not done yet. */
    @Transactional
    public void generatePoster(UUID videoId) {
        Media video = repository.findById(videoId).orElse(null);
        if (video == null || video.type() != MediaType.VIDEO || video.posterImageId() != null) {
            return; // gone, not a video, or already has a cover
        }

        Optional<VideoPosterExtractor.Poster> extracted = extract(video);
        if (extracted.isEmpty()) {
            log.info("video poster: no cover generated for {} (undecodable frame); leaving it uncovered", videoId);
            return;
        }
        VideoPosterExtractor.Poster poster = extracted.get();

        // The poster is its own media, so it needs its own id before its bytes can be keyed (the key is derived
        // from the id — see MediaObjectRef). Hence Media.of rather than Media.image, which would mint a second,
        // different id and leave the bytes under a key nothing references.
        UUID posterId = UUID.randomUUID();
        String posterKey = null;
        try {
            StoredFile stored = storage.store(new ByteArrayInputStream(poster.data()), poster.mimeType(),
                    MediaObjectRef.original(video.access().privacy(), posterId), null);
            posterKey = stored.storageKey();

            // The poster inherits the video's privacy and is owned by the video, so it is access-gated the same
            // way and cascade-deleted with it. Saving it publishes MediaEvent.Created -> its renditions generate.
            MediaOwner owner = new MediaOwner(Media.POSTER_OWNER_TYPE, videoId.toString());
            Media posterMedia = Media.of(posterId, MediaType.IMAGE, owner, stored, video.access());
            Media savedPoster = repository.save(posterMedia);

            video.attachPoster(savedPoster.id());
            repository.save(video);
        } catch (RuntimeException e) {
            if (posterKey != null) {
                storage.delete(posterKey); // don't leak the poster bytes if linking failed
            }
            log.error("video poster: failed to store/link the cover for {}", videoId, e);
            throw e;
        }
    }

    /**
     * Read the stored original through a seekable view rather than a stream: the demuxer needs the container index
     * before it can decode, and that index may be at either end of the file, so only a seekable source lets it fetch
     * the few regions it needs instead of the whole video.
     */
    private Optional<VideoPosterExtractor.Poster> extract(Media video) {
        try (SeekableByteChannel channel = storage.openSeekable(video.original().storageKey())) {
            return posterExtractor.extractPoster(channel, video.original().mimeType());
        } catch (IOException e) {
            throw new UncheckedIOException("video poster: failed to read original for " + video.id(), e);
        }
    }
}
