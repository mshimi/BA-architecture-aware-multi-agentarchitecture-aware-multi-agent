package com.example.demo.media.internal.infrastructure;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.example.demo.media.ImageVariant;
import com.example.demo.media.MediaPrivacy;
import com.example.demo.media.internal.domain.MediaObjectRef;
import com.example.demo.media.internal.domain.MediaStorage;
import com.example.demo.media.internal.domain.StoredFile;
import com.google.cloud.storage.Blob;
import com.google.cloud.storage.BlobId;
import com.google.cloud.storage.BlobInfo;
import com.google.cloud.storage.Storage;
import java.io.ByteArrayInputStream;
import java.time.Duration;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

/**
 * The GCS adapter's decisions, against a mocked client — routing, and the object metadata a browser fetching the
 * object directly will be told.
 *
 * <p>Metadata is the part worth testing hardest. Once public media is read from the CDN this application is not in
 * the response path, so anything not written here is a header nobody will ever send.
 */
@ExtendWith(MockitoExtension.class)
class GcsMediaStorageTest {

    @Mock
    Storage storage;

    private GcsMediaStorage adapter;

    private static final UUID ID = UUID.fromString("3f2a91c4-0d5e-4b7a-9c11-8e6d2f0a5b33");

    @BeforeEach
    void setUp() {
        adapter = new GcsMediaStorage(storage, properties(), java.time.Clock.systemUTC());
    }

    private static MediaStorageProperties properties() {
        return new MediaStorageProperties(
                new MediaStorageProperties.Local("/tmp/unused"),
                new MediaStorageProperties.Gcs(true, "njt-public", "njt-private", "https://cdn.example.test",
                        Duration.ofMinutes(10), Duration.ofMinutes(15), null, null));
    }

    private BlobInfo captureStore(MediaObjectRef ref, String mime, String downloadFilename) throws Exception {
        Blob written = mock(Blob.class);
        when(written.getSize()).thenReturn(42L);
        when(storage.createFrom(any(BlobInfo.class), any(java.io.InputStream.class))).thenReturn(written);

        adapter.store(new ByteArrayInputStream("bytes".getBytes()), mime, ref, downloadFilename);

        ArgumentCaptor<BlobInfo> info = ArgumentCaptor.forClass(BlobInfo.class);
        verify(storage).createFrom(info.capture(), any(java.io.InputStream.class));
        return info.getValue();
    }

    @Test
    void publicObjectsGoToThePublicBucketAtTheirCanonicalKey() throws Exception {
        BlobInfo info = captureStore(
                MediaObjectRef.rendition(MediaPrivacy.PUBLIC, ID, ImageVariant.MEDIUM), "image/jpeg", null);

        assertThat(info.getBlobId().getBucket()).isEqualTo("njt-public");
        assertThat(info.getBlobId().getName()).isEqualTo("public/" + ID + "/medium");
        assertThat(info.getContentType()).isEqualTo("image/jpeg");
    }

    @Test
    void privateObjectsGoToThePrivateBucket() throws Exception {
        BlobInfo info = captureStore(MediaObjectRef.original(MediaPrivacy.PRIVATE, ID), "application/pdf", null);

        assertThat(info.getBlobId().getBucket()).isEqualTo("njt-private");
        assertThat(info.getBlobId().getName()).isEqualTo("private/" + ID + "/original");
    }

    /**
     * A public object is written once at a key derived from its media id and never rewritten, so the CDN and the
     * browser may both keep it for a year. This header is the only thing that makes edge caching happen at all.
     */
    @Test
    void publicObjectsAreMarkedImmutable() throws Exception {
        BlobInfo info = captureStore(MediaObjectRef.original(MediaPrivacy.PUBLIC, ID), "image/jpeg", null);

        assertThat(info.getCacheControl()).isEqualTo("public, max-age=31536000, immutable");
    }

    /** A private object is reached through a short-lived URL; a shared cache holding it would outlive that. */
    @Test
    void privateObjectsAreMarkedUncacheable() throws Exception {
        BlobInfo info = captureStore(MediaObjectRef.original(MediaPrivacy.PRIVATE, ID), "application/pdf", null);

        assertThat(info.getCacheControl()).contains("private").contains("no-store");
        assertThat(info.getCacheControl()).doesNotContain("public");
    }

    /** Images are meant to render in place, so nothing tells the browser to download them. */
    @Test
    void imagesCarryNoDownloadDisposition() throws Exception {
        BlobInfo info = captureStore(MediaObjectRef.original(MediaPrivacy.PUBLIC, ID), "image/jpeg", null);

        assertThat(info.getContentDisposition()).isNull();
    }

    /**
     * A document's filename has to be decided at upload time, because when the browser fetches it from storage there
     * is no response of ours left to add a header to.
     */
    @Test
    void documentsCarryTheirDownloadFilename() throws Exception {
        BlobInfo info = captureStore(
                MediaObjectRef.original(MediaPrivacy.PRIVATE, ID), "application/pdf", "Rechnung Mai.pdf");

        assertThat(info.getContentDisposition())
                .startsWith("attachment;")
                .contains("filename=\"Rechnung Mai.pdf\"")
                .contains("filename*=UTF-8''Rechnung%20Mai.pdf");
    }

    @Test
    void statReportsWhatStorageHoldsAndEmptyWhenTheObjectIsGone() {
        Blob blob = mock(Blob.class);
        when(blob.exists()).thenReturn(true);
        when(blob.getSize()).thenReturn(1234L);
        when(blob.getContentType()).thenReturn("video/mp4");
        String key = "public/" + ID + "/original";
        when(storage.get(BlobId.of("njt-public", key))).thenReturn(blob);

        Optional<MediaStorage.ObjectStat> found = adapter.stat(key);

        assertThat(found).isPresent();
        assertThat(found.get().sizeBytes()).isEqualTo(1234L);
        assertThat(found.get().mimeType()).isEqualTo("video/mp4");

        String missing = "public/" + UUID.randomUUID() + "/original";
        when(storage.get(BlobId.of("njt-public", missing))).thenReturn(null);
        assertThat(adapter.stat(missing)).isEmpty();
    }

    @Test
    void deleteRoutesToTheRightBucket() {
        String key = "private/" + ID + "/original";

        adapter.delete(key);

        verify(storage).delete(BlobId.of("njt-private", key));
    }

    /**
     * A key whose prefix is not recognised is a bug — a hand-built string, or a row from a scheme that no longer
     * exists. Guessing a bucket would either hide it, or put private bytes somewhere the world can read.
     */
    @Test
    void anUnroutableKeyIsRejectedRatherThanGuessed() {
        assertThatThrownBy(() -> adapter.stat("some-legacy-random-key.jpg"))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("unroutable");
    }

    /** Staged uploads are unverified client bytes, so they are routed to the private bucket, never the public one. */
    @Test
    void stagedKeysRouteToThePrivateBucket() {
        adapter.delete("staging/" + UUID.randomUUID());

        ArgumentCaptor<BlobId> blob = ArgumentCaptor.forClass(BlobId.class);
        verify(storage).delete(blob.capture());
        assertThat(blob.getValue().getBucket()).isEqualTo("njt-private");
    }

    @Test
    void anInvalidRangeIsRejectedBeforeAnyRequest() {
        assertThatThrownBy(() -> adapter.openRange("public/" + ID + "/original", 5, 2))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("invalid range");
    }

    /** Descriptors report the canonical key, so what lands in the database is adapter-independent. */
    @Test
    void theStoredDescriptorCarriesTheCanonicalKey() throws Exception {
        Blob written = mock(Blob.class);
        when(written.getSize()).thenReturn(42L);
        when(storage.createFrom(any(BlobInfo.class), any(java.io.InputStream.class))).thenReturn(written);
        MediaObjectRef ref = MediaObjectRef.rendition(MediaPrivacy.PUBLIC, ID, ImageVariant.LARGE);

        StoredFile stored = adapter.store(new ByteArrayInputStream("b".getBytes()), "image/jpeg", ref, null);

        assertThat(stored.storageKey()).isEqualTo(ref.canonicalKey()).isEqualTo("public/" + ID + "/large");
        assertThat(stored.fileSizeBytes()).isEqualTo(42L);
    }
}
