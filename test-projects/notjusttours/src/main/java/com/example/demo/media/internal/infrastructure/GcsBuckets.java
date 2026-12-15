package com.example.demo.media.internal.infrastructure;

import com.example.demo.media.internal.domain.MediaObjectRef;
import com.google.cloud.storage.BlobId;

/**
 * Routes a storage key to the bucket that holds it.
 *
 * <p>Two buckets rather than two folders in one, so "can this leak?" is answered by bucket IAM instead of by
 * everyone remembering a prefix convention: the public bucket grants {@code allUsers} object read and sits behind
 * the CDN, the private bucket grants nothing publicly and has public access prevention on. A mistake in this class
 * is then a 404, not a disclosure.
 *
 * <p>The key keeps its {@code public/} or {@code private/} prefix inside the bucket even though the bucket already
 * implies it. That redundancy is deliberate: one key string stays meaningful across every adapter, a persisted
 * {@code StoredFile} identifies its object without also consulting the media's access record, and routing is a pure
 * function of the key — which is what lets {@code open}, {@code delete} and {@code stat} work from a key alone.
 */
final class GcsBuckets {

    private final String publicBucket;
    private final String privateBucket;

    GcsBuckets(MediaStorageProperties.Gcs gcs) {
        this.publicBucket = gcs.publicBucket();
        this.privateBucket = gcs.privateBucket();
    }

    /** The object at {@code storageKey}, in whichever bucket its prefix names. */
    BlobId blobFor(String storageKey) {
        return BlobId.of(bucketFor(storageKey), storageKey);
    }

    /**
     * Which bucket holds {@code storageKey}.
     *
     * <p>Throws on anything else rather than defaulting. A key whose prefix is not recognised is a bug — a hand-built
     * string, or a row from a scheme that no longer exists — and guessing would either hide it or, if the guess were
     * the public bucket, put private bytes somewhere the world can read.
     */
    String bucketFor(String storageKey) {
        if (storageKey == null || storageKey.isBlank()) {
            throw new IllegalArgumentException("storage key must not be blank");
        }
        if (storageKey.startsWith(MediaObjectRef.PUBLIC_PREFIX + "/")) {
            return publicBucket;
        }
        if (storageKey.startsWith(MediaObjectRef.PRIVATE_PREFIX + "/")
                || storageKey.startsWith(GcsMediaStagingStore.STAGING_PREFIX)) {
            // Staged uploads are unverified bytes from a client, so they live in the private bucket until they
            // have been checked — never anywhere a browser could reach them.
            return privateBucket;
        }
        throw new IllegalArgumentException("unroutable media storage key: " + storageKey);
    }

    /** The bucket public media is served from — the one fronted by the CDN. */
    String publicBucket() {
        return publicBucket;
    }

    /** The bucket private and not-yet-verified objects live in. Never public, never CDN-cached. */
    String privateBucket() {
        return privateBucket;
    }
}
