package com.example.demo.media.internal.application;

import com.example.demo.media.DeleteMediaUseCase;
import com.example.demo.media.MediaType;
import com.example.demo.media.internal.domain.Media;
import com.example.demo.media.internal.domain.MediaRepository;
import com.example.demo.media.internal.domain.MediaStorage;
import com.example.demo.shared.annotations.UseCase;
import java.util.ArrayList;
import java.util.List;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

/**
 * Implements {@link DeleteMediaUseCase}. Resolves the target media (by id / owning entity / owning
 * user), deletes their database rows, and removes the stored objects once that is committed.
 *
 * <p>The DB row is the authoritative record, so it is deleted first and the irreversible part — removing
 * the bytes — waits for the commit (see {@link #deleteObjectsAfterCommit}). Storage cleanup is then
 * best-effort: a failed object delete leaves a recoverable orphan rather than blocking the deletion.
 */
@UseCase
class DeleteMediaHandler implements DeleteMediaUseCase {

    private static final Logger log = LoggerFactory.getLogger(DeleteMediaHandler.class);

    private final MediaRepository repository;
    private final MediaStorage storage;

    DeleteMediaHandler(MediaRepository repository, MediaStorage storage) {
        this.repository = repository;
        this.storage = storage;
    }

    @Override
    @Transactional
    public void execute(Command command) {
        List<Media> targets = switch (command) {
            case ById byId -> repository.findById(byId.mediaId()).map(List::of).orElseGet(List::of);
            case ByParent byParent -> repository.findByEntity(byParent.parentType(), byParent.parentId());
            case ByParentId byParentId -> repository.findByEntityId(byParentId.parentId());
            case ByOwner byOwner -> repository.findByOwnerUser(byOwner.ownerId());
        };

        List<String> storageKeys = new ArrayList<>();
        deleteAll(targets, storageKeys);
        deleteObjectsAfterCommit(storageKeys);
    }

    private void deleteAll(List<Media> targets, List<String> storageKeys) {
        for (Media media : targets) {
            media.markDeleted();
            repository.delete(media);
            collectStorageKeys(media, storageKeys);
            if (media.type() == MediaType.VIDEO) {
                // A video's cover is a separate image media owned by the video — cascade it so it isn't orphaned.
                deleteAll(repository.findByEntity(Media.POSTER_OWNER_TYPE, media.id().toString()), storageKeys);
            }
        }
    }

    private static void collectStorageKeys(Media media, List<String> storageKeys) {
        storageKeys.add(media.original().storageKey());
        media.renditions().forEach(rendition -> storageKeys.add(rendition.file().storageKey()));
    }

    /**
     * Remove the objects only once the row deletions are actually committed.
     *
     * <p>Deleting rows is transactional and reversible; deleting stored objects is neither. Interleaving them —
     * as this used to — means a rollback after the first few files (an exception later in a {@code ByParent}
     * batch, or a commit failure) restores the rows while their bytes are gone: media that 500s on serve,
     * permanently. The same applies to callers that delete <em>through</em> this use case inside their own
     * transaction (a page image being replaced, a video cover being swapped) — deferring here fixes them too.
     *
     * <p>A failed post-commit delete leaves a sweepable orphan instead, which is the documented intent: the
     * row is authoritative, and {@code OrphanedMediaSweeper} reclaims the bytes.
     */
    private void deleteObjectsAfterCommit(List<String> storageKeys) {
        if (storageKeys.isEmpty()) {
            return;
        }
        if (!TransactionSynchronizationManager.isSynchronizationActive()) {
            storageKeys.forEach(this::safeDelete); // no transaction to wait for
            return;
        }
        TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
            @Override
            public void afterCommit() {
                storageKeys.forEach(DeleteMediaHandler.this::safeDelete);
                warnAboutCachedCopies(storageKeys);
            }
        });
    }

    /**
     * Say plainly that deleting a public object does not take it off the CDN.
     *
     * <p>Public objects are served with a year-long {@code immutable} lifetime, which is what makes edge caching
     * worth having — and it means an edge that has already fetched one will keep serving it long after the object
     * is gone. That is normally fine. It is not fine when something is deleted because it must stop being visible:
     * a photo taken down for rights or privacy reasons is still out there.
     *
     * <p>Logged rather than automated deliberately. Cache invalidation is rate-limited and takes minutes, so
     * wiring it into the delete path would make deletion itself flaky and slow — and most deletions do not need
     * it. This gives an operator the exact command for the ones that do.
     */
    private void warnAboutCachedCopies(List<String> storageKeys) {
        List<String> publicKeys = storageKeys.stream().filter(key -> key.startsWith("public/")).toList();
        if (publicKeys.isEmpty()) {
            return;
        }
        log.info("""
                media: deleted {} public object(s). Any CDN edge that already cached them will keep serving them \
                for up to a year — they are marked immutable. If this deletion has to take effect publicly \
                (rights, privacy, a takedown), invalidate them: {}""",
                publicKeys.size(),
                publicKeys.stream()
                        .map(key -> "gcloud compute url-maps invalidate-cdn-cache <url-map> --path=\"/" + key + "\"")
                        .toList());
    }

    private void safeDelete(String storageKey) {
        try {
            storage.delete(storageKey);
        } catch (RuntimeException ignored) {
            // best-effort: a failed object delete leaves a recoverable orphan, not a blocked deletion
        }
    }
}