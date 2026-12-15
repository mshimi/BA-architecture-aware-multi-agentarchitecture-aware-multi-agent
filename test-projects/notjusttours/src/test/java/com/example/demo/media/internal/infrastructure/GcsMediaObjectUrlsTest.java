package com.example.demo.media.internal.infrastructure;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.example.demo.media.MediaPrivacy;
import com.example.demo.media.internal.domain.MediaObjectUrls;
import com.google.auth.ServiceAccountSigner;
import com.google.cloud.storage.BlobInfo;
import com.google.cloud.storage.Storage;
import java.net.URL;
import java.net.URI;
import java.time.Duration;
import java.time.Instant;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

/**
 * How each privacy is turned into a URL — the security-critical half of the cloud adapters.
 *
 * <p>Two properties matter more than the rest. A public URL must be exactly what the frontend composes for itself
 * from a media id, or most of the site's images resolve to nothing. And a private URL must carry its own expiring
 * authorisation and must not point at the CDN, because an edge cache keyed on a URL that <em>is</em> the credential
 * would hand the object to whoever asked next.
 */
@ExtendWith(MockitoExtension.class)
class GcsMediaObjectUrlsTest {

    @Mock
    Storage storage;
    @Mock
    ServiceAccountSigner signer;

    private GcsMediaObjectUrls urls;

    private static final UUID ID = UUID.fromString("3f2a91c4-0d5e-4b7a-9c11-8e6d2f0a5b33");
    private static final Duration TTL = Duration.ofMinutes(10);

    @BeforeEach
    void setUp() {
        urls = new GcsMediaObjectUrls(storage, new MediaStorageProperties(
                new MediaStorageProperties.Local("/tmp/unused"),
                new MediaStorageProperties.Gcs(true, "njt-public", "njt-private", "https://cdn.example.test",
                        TTL, Duration.ofMinutes(15), null, null)),
                signer);
    }

    /**
     * The exact string the frontend builds independently: base + the storage key, nothing else. If these two ever
     * disagree, every public image on the site 404s at the edge.
     */
    @Test
    void publicMediaGetsThePlainCdnUrlForItsKey() {
        String key = "public/" + ID + "/medium";

        Optional<MediaObjectUrls.MediaLink> link = urls.readLink(key, MediaPrivacy.PUBLIC);

        assertThat(link).isPresent();
        assertThat(link.get().url()).isEqualTo(URI.create("https://cdn.example.test/public/" + ID + "/medium"));
    }

    /** No credential in it, so nothing to expire — which is what lets a CDN hold it for a year. */
    @Test
    void aPublicUrlNeverExpires() {
        Optional<MediaObjectUrls.MediaLink> link = urls.readLink("public/" + ID + "/original", MediaPrivacy.PUBLIC);

        assertThat(link.orElseThrow().expiresAt()).isNull();
    }

    @Test
    void privateMediaGetsAV4SignedUrlAgainstThePrivateBucket() throws Exception {
        when(storage.signUrl(any(BlobInfo.class), anyLong(), any(TimeUnit.class), any(), any()))
                .thenReturn(new URL("https://storage.googleapis.test/njt-private/x?X-Goog-Signature=abc"));
        String key = "private/" + ID + "/original";

        Optional<MediaObjectUrls.MediaLink> link = urls.readLink(key, MediaPrivacy.PRIVATE);

        assertThat(link).isPresent();
        assertThat(link.get().url().toString()).contains("X-Goog-Signature");

        ArgumentCaptor<BlobInfo> blob = ArgumentCaptor.forClass(BlobInfo.class);
        verify(storage).signUrl(blob.capture(), anyLong(), any(TimeUnit.class), any(), any());
        assertThat(blob.getValue().getBlobId().getBucket()).isEqualTo("njt-private");
        assertThat(blob.getValue().getBlobId().getName()).isEqualTo(key);
    }

    /**
     * Deliberately not the CDN. A shared edge cache keyed on a URL that is itself the authorisation would serve the
     * object to the next person who happened to request it.
     */
    @Test
    void aPrivateUrlDoesNotPointAtTheCdn() throws Exception {
        when(storage.signUrl(any(BlobInfo.class), anyLong(), any(TimeUnit.class), any(), any()))
                .thenReturn(new URL("https://storage.googleapis.test/njt-private/x?X-Goog-Signature=abc"));

        Optional<MediaObjectUrls.MediaLink> link = urls.readLink("private/" + ID + "/original", MediaPrivacy.PRIVATE);

        assertThat(link.orElseThrow().url().toString()).doesNotContain("cdn.example.test");
    }

    /**
     * The recorded expiry has to be at or before the signature's own, never after — the redirect's cache lifetime is
     * derived from it, and erring late would mean handing out a link storage has already started rejecting.
     */
    @Test
    void theRecordedExpiryIsNotLaterThanTheSignature() throws Exception {
        when(storage.signUrl(any(BlobInfo.class), anyLong(), any(TimeUnit.class), any(), any()))
                .thenReturn(new URL("https://storage.googleapis.test/x?X-Goog-Signature=abc"));
        Instant before = Instant.now();

        MediaObjectUrls.MediaLink link = urls.readLink("private/" + ID + "/original", MediaPrivacy.PRIVATE)
                .orElseThrow();

        assertThat(link.expiresAt()).isBetween(before.plus(TTL).minusSeconds(5), Instant.now().plus(TTL));
    }

    @Test
    void theConfiguredTtlIsWhatGetsSigned() throws Exception {
        when(storage.signUrl(any(BlobInfo.class), anyLong(), any(TimeUnit.class), any(), any()))
                .thenReturn(new URL("https://storage.googleapis.test/x?X-Goog-Signature=abc"));

        urls.readLink("private/" + ID + "/original", MediaPrivacy.PRIVATE);

        verify(storage).signUrl(any(BlobInfo.class), org.mockito.ArgumentMatchers.eq(600L),
                org.mockito.ArgumentMatchers.eq(TimeUnit.SECONDS), any(), any());
    }
}
