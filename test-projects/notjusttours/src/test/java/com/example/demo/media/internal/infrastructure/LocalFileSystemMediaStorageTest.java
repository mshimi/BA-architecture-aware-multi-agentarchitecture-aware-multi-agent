package com.example.demo.media.internal.infrastructure;

import static org.assertj.core.api.Assertions.assertThat;

import com.example.demo.media.ImageVariant;
import com.example.demo.media.MediaPrivacy;
import com.example.demo.media.internal.domain.MediaObjectRef;
import com.example.demo.media.internal.domain.MediaStorage;
import com.example.demo.media.internal.domain.StoredFile;
import java.io.ByteArrayInputStream;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.attribute.FileTime;
import java.time.Duration;
import java.time.Instant;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class LocalFileSystemMediaStorageTest {

    @TempDir
    Path baseDir;

    private LocalFileSystemMediaStorage storage() {
        return new LocalFileSystemMediaStorage(new MediaStorageProperties(
                new MediaStorageProperties.Local(baseDir.toString()), null), java.time.Clock.systemUTC());
    }

    @Test
    void storeWritesAtTheRefsKeyAndReturnsMatchingDescriptor() throws Exception {
        LocalFileSystemMediaStorage storage = storage();
        UUID id = UUID.randomUUID();
        byte[] data = "hello world".getBytes();

        StoredFile stored = storage.store(new ByteArrayInputStream(data), "image/jpeg",
                MediaObjectRef.original(MediaPrivacy.PUBLIC, id), null);

        assertThat(stored.mimeType()).isEqualTo("image/jpeg");
        assertThat(stored.fileSizeBytes()).isEqualTo(data.length);
        // The exact key, not a shape: it is derived from the id so a client can address it (MediaObjectRefTest).
        assertThat(stored.storageKey()).isEqualTo("public/" + id + "/original");
        assertThat(Files.exists(baseDir.resolve(stored.storageKey()))).isTrue();
    }

    /** All four of a media's objects live together under its id, which is what makes a whole item easy to reason about. */
    @Test
    void anImagesRenditionsSitBesideItsOriginal() {
        LocalFileSystemMediaStorage storage = storage();
        UUID id = UUID.randomUUID();

        storage.store(new ByteArrayInputStream("o".getBytes()), "image/jpeg",
                MediaObjectRef.original(MediaPrivacy.PUBLIC, id), null);
        for (ImageVariant variant : ImageVariant.values()) {
            storage.store(new ByteArrayInputStream("r".getBytes()), "image/jpeg",
                    MediaObjectRef.rendition(MediaPrivacy.PUBLIC, id, variant), null);
        }

        assertThat(baseDir.resolve("public").resolve(id.toString()))
                .isDirectoryContaining(p -> p.getFileName().toString().equals("original"))
                .isDirectoryContaining(p -> p.getFileName().toString().equals("thumbnail"))
                .isDirectoryContaining(p -> p.getFileName().toString().equals("medium"))
                .isDirectoryContaining(p -> p.getFileName().toString().equals("large"));
    }

    /** Deterministic keys make a retried upload overwrite rather than leak an orphan under a fresh random key. */
    @Test
    void storingTwiceAtTheSameRefOverwrites() throws Exception {
        LocalFileSystemMediaStorage storage = storage();
        MediaObjectRef ref = MediaObjectRef.original(MediaPrivacy.PUBLIC, UUID.randomUUID());

        storage.store(new ByteArrayInputStream("first attempt".getBytes()), "image/jpeg", ref, null);
        StoredFile second = storage.store(new ByteArrayInputStream("second".getBytes()), "image/jpeg", ref, null);

        assertThat(second.storageKey()).isEqualTo(ref.canonicalKey());
        try (InputStream in = storage.open(second.storageKey())) {
            assertThat(in.readAllBytes()).isEqualTo("second".getBytes());
        }
    }

    @Test
    void openReadsBackIdenticalBytesAndDeleteRemoves() throws Exception {
        LocalFileSystemMediaStorage storage = storage();
        UUID id = UUID.randomUUID();
        byte[] data = "the quick brown fox".getBytes();
        StoredFile stored = storage.store(new ByteArrayInputStream(data), "application/pdf",
                MediaObjectRef.original(MediaPrivacy.PRIVATE, id), null);

        assertThat(stored.storageKey()).isEqualTo("private/" + id + "/original");
        try (InputStream in = storage.open(stored.storageKey())) {
            assertThat(in.readAllBytes()).isEqualTo(data);
        }

        storage.delete(stored.storageKey());
        assertThat(Files.exists(baseDir.resolve(stored.storageKey()))).isFalse();
    }

    @Test
    void openRangeReadsExactlyTheRequestedSlice() throws Exception {
        LocalFileSystemMediaStorage storage = storage();
        byte[] data = "0123456789".getBytes();
        StoredFile stored = storage.store(new ByteArrayInputStream(data), "video/mp4",
                MediaObjectRef.original(MediaPrivacy.PUBLIC, UUID.randomUUID()), null);

        // Middle slice [2, 5] -> "2345".
        try (InputStream in = storage.openRange(stored.storageKey(), 2, 5)) {
            assertThat(in.readAllBytes()).isEqualTo("2345".getBytes());
        }
        // From an offset to the end [4, 9] -> "456789".
        try (InputStream in = storage.openRange(stored.storageKey(), 4, 9)) {
            assertThat(in.readAllBytes()).isEqualTo("456789".getBytes());
        }
        // A single byte [0, 0] -> "0".
        try (InputStream in = storage.openRange(stored.storageKey(), 0, 0)) {
            assertThat(in.readAllBytes()).isEqualTo("0".getBytes());
        }
    }

    /**
     * {@code stat} reports what storage actually holds. An absent object answers empty rather than throwing, which
     * is what lets the serve path answer 404 for a row whose bytes have gone instead of failing mid-response.
     */
    @Test
    void statReportsTheStoredSizeAndEmptyForAMissingObject() {
        LocalFileSystemMediaStorage storage = storage();
        StoredFile stored = storage.store(new ByteArrayInputStream("0123456789".getBytes()), "image/png",
                MediaObjectRef.original(MediaPrivacy.PUBLIC, UUID.randomUUID()), null);

        Optional<MediaStorage.ObjectStat> found = storage.stat(stored.storageKey());

        assertThat(found).isPresent();
        assertThat(found.get().sizeBytes()).isEqualTo(10);
        assertThat(storage.stat("public/" + UUID.randomUUID() + "/original")).isEmpty();
    }

    @Test
    void keysOlderThanReportsAgedStorageObjectsOnly() throws Exception {
        LocalFileSystemMediaStorage storage = storage();
        StoredFile old = storage.store(new ByteArrayInputStream("old".getBytes()), "image/jpeg",
                MediaObjectRef.original(MediaPrivacy.PUBLIC, UUID.randomUUID()), null);
        StoredFile fresh = storage.store(new ByteArrayInputStream("new".getBytes()), "image/jpeg",
                MediaObjectRef.original(MediaPrivacy.PUBLIC, UUID.randomUUID()), null);
        age(baseDir.resolve(old.storageKey()), Duration.ofHours(3));

        Set<String> keys = storage.keysOlderThan(Duration.ofHours(1));

        assertThat(keys).containsExactly(old.storageKey());
        assertThat(keys).doesNotContain(fresh.storageKey());
    }

    /**
     * The staging store shares this volume but is <em>not</em> part of this key space. Reporting its objects would
     * make the orphan sweep — which diffs these keys against {@code Media} rows — delete every aged staged upload,
     * i.e. exactly the files the recovery job exists to rescue.
     */
    @Test
    void keysOlderThanExcludesTheStagingSubtreeOnTheSameVolume() throws Exception {
        LocalFileSystemMediaStorage storage = storage();
        StoredFile media = storage.store(new ByteArrayInputStream("m".getBytes()), "image/jpeg",
                MediaObjectRef.original(MediaPrivacy.PUBLIC, UUID.randomUUID()), null);
        Path stagedUpload = write(baseDir.resolve("staging").resolve("11111111-2222-3333-4444-555555555555"));
        for (Path aged : new Path[] {baseDir.resolve(media.storageKey()), stagedUpload}) {
            age(aged, Duration.ofHours(3));
        }

        Set<String> keys = storage.keysOlderThan(Duration.ofHours(1));

        assertThat(keys).containsExactly(media.storageKey());
        assertThat(keys).noneMatch(key -> key.startsWith("staging/"));
        assertThat(stagedUpload).exists(); // and nothing in this call could lead the sweep to delete it
    }

    private static Path write(Path path) throws Exception {
        Files.createDirectories(path.getParent());
        return Files.write(path, "bytes".getBytes());
    }

    private static void age(Path path, Duration by) throws Exception {
        Files.setLastModifiedTime(path, FileTime.from(Instant.now().minus(by)));
    }
}
