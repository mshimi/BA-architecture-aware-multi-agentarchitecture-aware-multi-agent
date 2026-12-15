package com.example.demo.media.internal.infrastructure;

import com.example.demo.media.MediaPrivacy;
import com.example.demo.media.internal.domain.ContentDispositions;
import com.example.demo.media.internal.domain.MediaObjectRef;
import com.example.demo.media.internal.domain.MediaStorage;
import com.example.demo.media.internal.domain.StoredFile;
import com.google.api.gax.paging.Page;
import com.google.cloud.ReadChannel;
import com.google.cloud.storage.Blob;
import com.google.cloud.storage.BlobId;
import com.google.cloud.storage.BlobInfo;
import com.google.cloud.storage.Storage;
import com.google.cloud.storage.StorageException;
import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.nio.channels.Channels;
import java.nio.channels.SeekableByteChannel;
import java.time.Duration;
import java.time.Instant;
import java.util.HashSet;
import java.util.Optional;
import java.util.Set;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.retry.annotation.Backoff;
import org.springframework.retry.annotation.Retryable;
import org.springframework.stereotype.Component;

/**
 * {@link MediaStorage} over Google Cloud Storage — the production adapter, active when
 * {@code media.storage.gcs.enabled} is true.
 *
 * <p>Beyond holding the bytes, this adapter decides what a browser fetching an object <em>directly</em> will be told
 * about it. Content type, cache lifetime and download disposition are written as object metadata at store time,
 * because once public media is read from the CDN this application is no longer in the response path and has no
 * second chance to add a header.
 *
 * <p>Caching is set to match what the key already guarantees: a public object lives at a key derived from its media
 * id and is never rewritten, so it is genuinely immutable and can sit at the edge for a year. Private objects are
 * marked uncacheable — they are reached through short-lived signed URLs, and a shared cache holding one would
 * outlive the authorisation that produced it.
 *
 * <p><strong>Retry policy:</strong> the idempotent metadata operations ({@link #ingestStaged} — a
 * storage-side copy re-runnable at will — and {@link #delete}) retry transient {@link StorageException}s.
 * {@link #store} deliberately does <em>not</em>: it consumes a one-shot {@link InputStream}, and a second
 * attempt would re-read an exhausted stream and silently write a truncated object — the caller owns any
 * retry there because only the caller can reproduce the bytes.
 */
@Component
@ConditionalOnProperty(name = "media.storage.gcs.enabled", havingValue = "true")
class GcsMediaStorage implements MediaStorage {

    /** Public objects never change at a given key, so both the CDN and the browser may keep them indefinitely. */
    private static final String PUBLIC_CACHE_CONTROL = "public, max-age=31536000, immutable";

    /** Private objects must not be retained by anything shared. */
    private static final String PRIVATE_CACHE_CONTROL = "private, no-store";

    private final Storage storage;
    private final java.time.Clock clock;
    private final GcsBuckets buckets;

    GcsMediaStorage(Storage storage, MediaStorageProperties properties, java.time.Clock clock) {
        this.clock = clock;
        this.storage = storage;
        this.buckets = new GcsBuckets(properties.gcs());
    }

    @Override
    public StoredFile store(InputStream content, String mimeType, MediaObjectRef ref, String downloadFilename) {
        String key = ref.canonicalKey();
        BlobInfo info = BlobInfo.newBuilder(buckets.blobFor(key))
                .setContentType(mimeType)
                .setCacheControl(ref.privacy() == MediaPrivacy.PUBLIC ? PUBLIC_CACHE_CONTROL : PRIVATE_CACHE_CONTROL)
                .setContentDisposition(ContentDispositions.forObject(mimeType, downloadFilename))
                .build();
        try {
            Blob written = storage.createFrom(info, content);
            return new StoredFile(key, mimeType, written.getSize());
        } catch (IOException e) {
            throw new UncheckedIOException("media storage: failed to write " + key, e);
        }
    }

    @Override
    @Retryable(retryFor = StorageException.class, maxAttempts = 3, backoff = @Backoff(delay = 500, multiplier = 2))
    public StoredFile ingestStaged(String stagingKey, MediaObjectRef ref, String mimeType, String downloadFilename) {
        String key = ref.canonicalKey();
        BlobInfo target = BlobInfo.newBuilder(buckets.blobFor(key))
                .setContentType(mimeType)
                .setCacheControl(ref.privacy() == MediaPrivacy.PUBLIC ? PUBLIC_CACHE_CONTROL : PRIVATE_CACHE_CONTROL)
                .setContentDisposition(ContentDispositions.forObject(mimeType, downloadFilename))
                .build();

        // A storage-side copy: the bytes go bucket-to-bucket without passing through this process, which is what
        // makes accepting a 100 MB video worth doing at all. The metadata is rewritten here rather than inherited,
        // because the staged object's was whatever the client's PUT declared and none of it is trusted.
        Blob copied = storage.copy(Storage.CopyRequest.newBuilder()
                .setSource(buckets.blobFor(stagingKey))
                .setTarget(target)
                .build()).getResult();

        return new StoredFile(key, mimeType, copied.getSize());
    }

    @Override
    public InputStream open(String storageKey) {
        return Channels.newInputStream(reader(storageKey));
    }

    @Override
    public InputStream openRange(String storageKey, long start, long endInclusive) {
        if (start < 0 || endInclusive < start) {
            throw new IllegalArgumentException("invalid range [" + start + ", " + endInclusive + "]");
        }
        ReadChannel channel = reader(storageKey);
        try {
            // A ranged read, not a read-and-discard: seek() moves the offset of the underlying GET, so nothing
            // before `start` is ever transferred. The bound then stops the stream at the end of the range.
            channel.seek(start);
        } catch (IOException e) {
            closeQuietly(channel);
            throw new UncheckedIOException("media storage: failed to seek " + storageKey, e);
        }
        return new BoundedInputStream(Channels.newInputStream(channel), endInclusive - start + 1);
    }

    @Override
    public SeekableByteChannel openSeekable(String storageKey) {
        // The size has to be known up front: a seekable view must be able to answer size() and detect EOF, and the
        // object's own metadata is the only authority for that.
        Blob blob = storage.get(buckets.blobFor(storageKey));
        if (blob == null || !blob.exists()) {
            throw new UncheckedIOException(
                    new java.io.FileNotFoundException("media storage: no object at " + storageKey));
        }
        return new GcsSeekableChannel(storage, blob.getBlobId(), blob.getSize());
    }

    @Override
    public Optional<ObjectStat> stat(String storageKey) {
        Blob blob = storage.get(buckets.blobFor(storageKey));
        return blob == null || !blob.exists()
                ? Optional.empty()
                : Optional.of(new ObjectStat(blob.getSize(), blob.getContentType()));
    }

    @Override
    @Retryable(retryFor = StorageException.class, maxAttempts = 3, backoff = @Backoff(delay = 500, multiplier = 2))
    public void delete(String storageKey) {
        storage.delete(buckets.blobFor(storageKey)); // false simply means it was already gone
    }

    /**
     * {@inheritDoc}
     *
     * <p>Only the two media key spaces are listed, by prefix. That is what keeps staged uploads out of the result:
     * they live under a different prefix in the private bucket, are referenced by {@code media_staging} rather than
     * by any {@code Media} row, and would therefore be classified as orphans and deleted by the sweep — destroying
     * exactly the bytes the recovery job exists to rescue. Excluding them by never enumerating them is stronger than
     * filtering them out afterwards, because a new prefix cannot be forgotten here.
     */
    @Override
    public Set<String> keysOlderThan(Duration minimumAge) {
        Instant cutoff = clock.instant().minus(minimumAge);
        Set<String> keys = new HashSet<>();
        collectAged(buckets.publicBucket(), MediaObjectRef.PUBLIC_PREFIX + "/", cutoff, keys);
        collectAged(buckets.privateBucket(), MediaObjectRef.PRIVATE_PREFIX + "/", cutoff, keys);
        return keys;
    }

    private void collectAged(String bucket, String prefix, Instant cutoff, Set<String> into) {
        Page<Blob> page = storage.list(bucket,
                Storage.BlobListOption.prefix(prefix),
                Storage.BlobListOption.fields(Storage.BlobField.NAME, Storage.BlobField.UPDATED));
        for (Blob blob : page.iterateAll()) {
            java.time.OffsetDateTime updated = blob.getUpdateTimeOffsetDateTime();
            if (updated != null && updated.toInstant().isBefore(cutoff)) {
                into.add(blob.getName());
            }
        }
    }

    private ReadChannel reader(String storageKey) {
        BlobId blobId = buckets.blobFor(storageKey);
        try {
            return storage.reader(blobId);
        } catch (RuntimeException e) {
            throw new UncheckedIOException("media storage: failed to open " + storageKey,
                    new IOException(e));
        }
    }

    private static void closeQuietly(ReadChannel channel) {
        try {
            channel.close();
        } catch (RuntimeException ignored) {
            // the original failure is what matters
        }
    }
}
