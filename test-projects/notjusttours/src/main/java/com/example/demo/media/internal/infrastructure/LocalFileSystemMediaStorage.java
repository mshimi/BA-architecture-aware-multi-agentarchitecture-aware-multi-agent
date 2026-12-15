package com.example.demo.media.internal.infrastructure;

import com.example.demo.media.internal.domain.MediaObjectRef;
import com.example.demo.media.internal.domain.MediaStorage;
import com.example.demo.media.internal.domain.StoredFile;
import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.nio.channels.SeekableByteChannel;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.nio.file.StandardOpenOption;
import java.time.Duration;
import java.time.Instant;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

/**
 * {@link MediaStorage} backed by the local filesystem — the development adapter, and the default. Active unless
 * {@code media.storage.gcs.enabled} is true, in which case {@code GcsMediaStorage} takes over.
 *
 * <p>Objects are written under a configured base directory at the key the caller's {@link MediaObjectRef} composes,
 * so a media item's four objects sit together under {@code {public|private}/{mediaId}/}.
 *
 * <p>A local directory has nowhere to keep object metadata, so {@code downloadFilename} is not persisted here — the
 * serve path reads it from the {@code Media} aggregate instead. Cloud adapters store it on the object so it also
 * applies when a client fetches the bytes directly.
 */
@Component
@ConditionalOnProperty(name = "media.storage.gcs.enabled", havingValue = "false", matchIfMissing = true)
class LocalFileSystemMediaStorage implements MediaStorage {

    private final Path basePath;
    private final java.time.Clock clock;

    LocalFileSystemMediaStorage(MediaStorageProperties properties, java.time.Clock clock) {
        this.clock = clock;
        this.basePath = Path.of(properties.local().basePath());
    }

    @Override
    public StoredFile store(InputStream content, String mimeType, MediaObjectRef ref, String downloadFilename) {
        String key = ref.canonicalKey();
        Path target = basePath.resolve(key);
        long size;
        try {
            Files.createDirectories(target.getParent());
            size = Files.copy(content, target, StandardCopyOption.REPLACE_EXISTING);
        } catch (IOException e) {
            throw new UncheckedIOException("media storage: failed to write " + key, e);
        }
        return new StoredFile(key, mimeType, size);
    }

    @Override
    public StoredFile ingestStaged(String stagingKey, MediaObjectRef ref, String mimeType, String downloadFilename) {
        // Staging shares this volume, so the move is a rename where the filesystem allows it and a copy otherwise.
        Path staged = basePath.resolve(stagingKey);
        Path target = basePath.resolve(ref.canonicalKey());
        try {
            Files.createDirectories(target.getParent());
            Files.copy(staged, target, StandardCopyOption.REPLACE_EXISTING);
            return new StoredFile(ref.canonicalKey(), mimeType, Files.size(target));
        } catch (IOException e) {
            throw new UncheckedIOException("media storage: failed to ingest " + stagingKey, e);
        }
    }

    @Override
    public InputStream open(String storageKey) {
        try {
            return Files.newInputStream(basePath.resolve(storageKey));
        } catch (IOException e) {
            throw new UncheckedIOException("media storage: failed to open " + storageKey, e);
        }
    }

    @Override
    public InputStream openRange(String storageKey, long start, long endInclusive) {
        if (start < 0 || endInclusive < start) {
            throw new IllegalArgumentException("invalid range [" + start + ", " + endInclusive + "]");
        }
        long length = endInclusive - start + 1;
        try {
            // Seek to the start (skipNBytes throws if the object is shorter than start) and cap the stream at the
            // range length so the caller never reads past endInclusive. On a local FileInputStream skip() is a
            // cheap seek; a cloud adapter instead issues a ranged GET.
            InputStream in = Files.newInputStream(basePath.resolve(storageKey));
            try {
                in.skipNBytes(start);
            } catch (IOException e) {
                in.close();
                throw e;
            }
            return new BoundedInputStream(in, length);
        } catch (IOException e) {
            throw new UncheckedIOException("media storage: failed to open range of " + storageKey, e);
        }
    }

    @Override
    public SeekableByteChannel openSeekable(String storageKey) {
        try {
            return Files.newByteChannel(basePath.resolve(storageKey), StandardOpenOption.READ);
        } catch (IOException e) {
            throw new UncheckedIOException("media storage: failed to open " + storageKey + " for seeking", e);
        }
    }

    @Override
    public Optional<ObjectStat> stat(String storageKey) {
        Path target = basePath.resolve(storageKey);
        if (!Files.isRegularFile(target)) {
            return Optional.empty();
        }
        try {
            // A local file carries no stored content type. Everything this adapter serves is described by the
            // StoredFile row that references it, so the caller already has an authoritative mime; report null
            // rather than guessing from the (deliberately extension-free) key.
            return Optional.of(new ObjectStat(Files.size(target), null));
        } catch (IOException e) {
            throw new UncheckedIOException("media storage: failed to stat " + storageKey, e);
        }
    }

    @Override
    public void delete(String storageKey) {
        try {
            Files.deleteIfExists(basePath.resolve(storageKey));
        } catch (IOException e) {
            throw new UncheckedIOException("media storage: failed to delete " + storageKey, e);
        }
    }

    @Override
    public Set<String> keysOlderThan(Duration minimumAge) {
        if (Files.notExists(basePath)) {
            return Set.of();
        }
        Instant cutoff = clock.instant().minus(minimumAge);
        try (Stream<Path> files = Files.walk(basePath)) {
            return files
                    .filter(Files::isRegularFile)
                    .filter(path -> lastModified(path).isBefore(cutoff))
                    // Key is the base-relative path with forward slashes (matches the keys produced by store()).
                    .map(path -> basePath.relativize(path).toString().replace('\\', '/'))
                    .filter(LocalFileSystemMediaStorage::isStorageKey)
                    .collect(Collectors.toSet());
        } catch (IOException e) {
            throw new UncheckedIOException("media storage: failed to list " + basePath, e);
        }
    }

    /**
     * The one subdirectory of the media volume that belongs to <em>another</em> store, not to this key space: the
     * staging store's pending uploads. They share the volume for locality only — files there are referenced by
     * {@code media_staging} rows, never by a {@code Media} row, so an orphan sweep that saw them would classify
     * every one as garbage and delete exactly the staged bytes the recovery job exists to rescue.
     *
     * <p>The video extractor's {@code scratch/} directory used to be here too. It is gone: posters are now decoded
     * by seeking within the stored object, so nothing copies a video onto this volume to read one frame out of it.
     */
    private static final Set<String> RESERVED_PREFIXES = Set.of("staging/");

    /** Whether a base-relative path is a key in <em>this</em> store's key space (see {@link #RESERVED_PREFIXES}). */
    private static boolean isStorageKey(String key) {
        return RESERVED_PREFIXES.stream().noneMatch(key::startsWith);
    }

    private static Instant lastModified(Path path) {
        try {
            return Files.getLastModifiedTime(path).toInstant();
        } catch (IOException e) {
            throw new UncheckedIOException("media storage: failed to stat " + path, e);
        }
    }
}
