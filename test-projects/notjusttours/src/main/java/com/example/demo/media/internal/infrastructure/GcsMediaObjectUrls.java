package com.example.demo.media.internal.infrastructure;

import com.example.demo.media.MediaPrivacy;
import com.example.demo.media.internal.domain.MediaObjectUrls;
import com.google.auth.ServiceAccountSigner;
import com.google.cloud.storage.BlobInfo;
import com.google.cloud.storage.Storage;
import com.google.cloud.storage.HttpMethod;
import java.net.URI;
import java.time.Duration;
import java.time.Instant;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.TimeUnit;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

/**
 * {@link MediaObjectUrls} over Google Cloud Storage: hands the browser a URL it can fetch the object from itself.
 *
 * <p>The two privacies are answered in genuinely different ways, and it matters which:
 *
 * <ul>
 *   <li><strong>Public</strong> — the CDN URL for the object, composed, not signed. There is no credential in it and
 *       nothing to expire, so an edge cache and a browser can both keep it indefinitely. This is also the exact URL
 *       the frontend builds for itself from a media id, which is what lets most public reads skip this application
 *       altogether; the two must agree, and both simply append the storage key to the configured base.</li>
 *   <li><strong>Private</strong> — a V4 signed URL, valid for minutes, pointing straight at storage rather than at
 *       the CDN. Deliberately not the CDN: an edge cache keyed on a URL that <em>is</em> the authorisation would
 *       serve the object to whoever asked for it next.</li>
 * </ul>
 *
 * <p>Signing does not consult the object, so a URL can be minted for something that does not exist — access is the
 * caller's business, and existence is answered by storage when the browser follows the link.
 */
@Component
@ConditionalOnProperty(name = "media.storage.gcs.enabled", havingValue = "true")
class GcsMediaObjectUrls implements MediaObjectUrls {

    /** Storage rejects the write if anything already exists at the key — see {@link #uploadTarget}. */
    private static final String IF_GENERATION_MATCH = "x-goog-if-generation-match";

    private final Storage storage;
    private final GcsBuckets buckets;
    private final String publicBaseUrl;
    private final Duration signedUrlTtl;
    private final Duration uploadUrlTtl;
    private final ServiceAccountSigner signer;

    GcsMediaObjectUrls(Storage storage, MediaStorageProperties properties, ServiceAccountSigner signer) {
        this.storage = storage;
        this.buckets = new GcsBuckets(properties.gcs());
        this.publicBaseUrl = properties.gcs().publicBaseUrl();
        this.signedUrlTtl = properties.gcs().signedUrlTtl();
        this.uploadUrlTtl = properties.gcs().uploadUrlTtl();
        this.signer = signer;
    }

    @Override
    public Optional<MediaLink> readLink(String storageKey, MediaPrivacy privacy) {
        if (privacy == MediaPrivacy.PUBLIC) {
            return Optional.of(MediaLink.permanent(URI.create(publicBaseUrl + "/" + storageKey)));
        }
        return Optional.of(signedRead(storageKey));
    }

    /**
     * A signed PUT into the private bucket's staging area.
     *
     * <p>Three things are signed alongside the path, and each closes a different hole:
     *
     * <ul>
     *   <li><strong>The object path.</strong> The client never sees or influences it — the id is generated here —
     *       and altering it invalidates the signature, so a target cannot be retargeted at another object.</li>
     *   <li><strong>{@code x-goog-if-generation-match: 0}.</strong> Storage refuses the PUT if anything already
     *       exists at that key, so a captured URL cannot be replayed to overwrite the bytes someone else just
     *       uploaded within its lifetime.</li>
     *   <li><strong>The content type.</strong> Fixed at signing, so the object cannot be published under a type
     *       the client swapped in afterwards. It is still only a claim about the bytes — that gets checked against
     *       the file's actual signature when the upload is completed.</li>
     * </ul>
     */
    @Override
    public Optional<UploadTarget> uploadTarget(String stagingKey, String mimeType) {
        BlobInfo blob = BlobInfo.newBuilder(buckets.blobFor(stagingKey))
                .setContentType(mimeType)
                .build();
        Map<String, String> headers = Map.of(
                "Content-Type", mimeType,
                IF_GENERATION_MATCH, "0");

        Instant expiresAt = Instant.now().plus(uploadUrlTtl);
        URI url = URI.create(storage.signUrl(blob, uploadUrlTtl.toSeconds(), TimeUnit.SECONDS,
                Storage.SignUrlOption.httpMethod(HttpMethod.PUT),
                Storage.SignUrlOption.withExtHeaders(headers),
                Storage.SignUrlOption.withV4Signature(),
                Storage.SignUrlOption.signWith(signer)).toString());

        return Optional.of(new UploadTarget(url, "PUT", headers, expiresAt));
    }

    private MediaLink signedRead(String storageKey) {
        BlobInfo blob = BlobInfo.newBuilder(buckets.blobFor(storageKey)).build();
        // expiresAt is recorded before signing so it can only ever be pessimistic — a caller that caches the
        // redirect will always stop reusing it a little early rather than a little late.
        Instant expiresAt = Instant.now().plus(signedUrlTtl);
        URI url = URI.create(storage.signUrl(blob, signedUrlTtl.toSeconds(), TimeUnit.SECONDS,
                Storage.SignUrlOption.withV4Signature(),
                Storage.SignUrlOption.signWith(signer)).toString());
        return new MediaLink(url, expiresAt);
    }
}
