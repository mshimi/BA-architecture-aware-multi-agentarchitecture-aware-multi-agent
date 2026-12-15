package com.example.demo.media.internal.infrastructure;

import com.example.demo.media.internal.domain.MediaStagingStore;
import com.example.demo.media.internal.domain.StoredFile;
import com.google.cloud.storage.Blob;
import com.google.cloud.storage.BlobId;
import com.google.cloud.storage.BlobInfo;
import com.google.cloud.storage.Storage;
import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.nio.channels.Channels;
import java.util.UUID;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

/**
 * {@link MediaStagingStore} over Google Cloud Storage, active alongside {@link GcsMediaStorage}.
 *
 * <p>Staged objects go in the <strong>private</strong> bucket under {@link #STAGING_PREFIX}, never the public one.
 * They are bytes a client supplied and nothing has checked yet, so until processing has verified them they must not
 * be reachable by a browser — and a public bucket with a CDN in front is about the most reachable place there is.
 *
 * <p>The prefix is also what keeps them out of the orphan sweep: {@link GcsMediaStorage#keysOlderThan} enumerates
 * only the two media key spaces, so a staged object is never offered up as garbage. It is referenced by a
 * {@code media_staging} row rather than a {@code Media} one, and a sweep that saw it would delete precisely what the
 * recovery job exists to rescue.
 */
@Component
@ConditionalOnProperty(name = "media.storage.gcs.enabled", havingValue = "true")
class GcsMediaStagingStore implements MediaStagingStore {

    /** Key space for pending uploads. Shares the private bucket with private media, but not its prefix. */
    static final String STAGING_PREFIX = "staging/";

    private final Storage storage;
    private final GcsBuckets buckets;

    GcsMediaStagingStore(Storage storage, MediaStorageProperties properties) {
        this.storage = storage;
        this.buckets = new GcsBuckets(properties.gcs());
    }

    @Override
    public StoredFile stage(InputStream content, String mimeType) {
        String key = STAGING_PREFIX + UUID.randomUUID();
        BlobInfo info = BlobInfo.newBuilder(BlobId.of(buckets.privateBucket(), key))
                .setContentType(mimeType)
                .setCacheControl("private, no-store")
                .build();
        try {
            Blob written = storage.createFrom(info, content);
            return new StoredFile(key, mimeType, written.getSize());
        } catch (IOException e) {
            throw new UncheckedIOException("media staging: failed to write " + key, e);
        }
    }

    @Override
    public String keyFor(UUID mediaId) {
        return STAGING_PREFIX + mediaId;
    }

    @Override
    public InputStream open(String stagingKey) {
        return Channels.newInputStream(storage.reader(BlobId.of(buckets.privateBucket(), stagingKey)));
    }

    @Override
    public void delete(String stagingKey) {
        storage.delete(BlobId.of(buckets.privateBucket(), stagingKey));
    }
}
