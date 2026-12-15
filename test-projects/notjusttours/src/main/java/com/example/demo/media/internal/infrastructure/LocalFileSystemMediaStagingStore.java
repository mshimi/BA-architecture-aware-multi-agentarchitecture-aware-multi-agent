package com.example.demo.media.internal.infrastructure;

import com.example.demo.media.internal.domain.MediaStagingStore;
import com.example.demo.media.internal.domain.StoredFile;
import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.UUID;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

/**
 * {@link MediaStagingStore} backed by the local filesystem, under a {@code staging/} subdirectory of the media
 * base path — fast, and durable enough when the process owns its disk.
 *
 * <p>Local staging is therefore <em>not</em> viable on ephemeral infrastructure: a container that is recycled takes
 * its staged bytes with it, and the recovery job would then retry a file that can never appear. So this adapter is
 * paired with a cloud one on the same switch as {@code MediaStorage} rather than staying local unconditionally.
 *
 * <p>Keys carry the {@code staging/} prefix and are resolved against the media base path, not against the staging
 * directory. That makes one key string mean the same thing to both stores, which is what lets
 * {@code MediaStorage.ingestStaged} promote a staged object without knowing where staging lives — and it is the
 * same prefix the orphan sweep excludes.
 */
@Component
@ConditionalOnProperty(name = "media.storage.gcs.enabled", havingValue = "false", matchIfMissing = true)
class LocalFileSystemMediaStagingStore implements MediaStagingStore {

    /** Shared with the storage adapter's reserved prefixes — staged objects are not part of the media key space. */
    static final String STAGING_PREFIX = "staging/";

    private final Path basePath;

    LocalFileSystemMediaStagingStore(MediaStorageProperties properties) {
        this.basePath = Path.of(properties.local().basePath());
    }

    @Override
    public StoredFile stage(InputStream content, String mimeType) {
        String key = STAGING_PREFIX + UUID.randomUUID();
        Path target = basePath.resolve(key);
        long size;
        try {
            Files.createDirectories(target.getParent());
            size = Files.copy(content, target, StandardCopyOption.REPLACE_EXISTING);
        } catch (IOException e) {
            throw new UncheckedIOException("media staging: failed to write " + key, e);
        }
        return new StoredFile(key, mimeType, size);
    }

    @Override
    public String keyFor(UUID mediaId) {
        return STAGING_PREFIX + mediaId;
    }

    @Override
    public InputStream open(String stagingKey) {
        try {
            return Files.newInputStream(basePath.resolve(stagingKey));
        } catch (IOException e) {
            throw new UncheckedIOException("media staging: failed to open " + stagingKey, e);
        }
    }

    @Override
    public void delete(String stagingKey) {
        try {
            Files.deleteIfExists(basePath.resolve(stagingKey));
        } catch (IOException e) {
            throw new UncheckedIOException("media staging: failed to delete " + stagingKey, e);
        }
    }
}
