package com.example.demo.media.internal.application;

import com.example.demo.media.internal.domain.MediaRepository;
import com.example.demo.media.internal.domain.MediaStorage;
import com.example.demo.shared.cron.CronJob;
import java.time.Duration;
import java.util.Set;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

/**
 * Periodically deletes <em>orphaned</em> stored files — objects in {@link MediaStorage} that no {@link
 * com.example.demo.media.internal.domain.Media Media} row references.
 *
 * <p>Why this is needed: an upload writes its bytes to storage immediately, but the {@code Media} row is
 * written inside the caller's transaction. If that transaction rolls back (e.g. a register-excursion use case
 * fails after uploading some images), the rows are gone but the files remain. Rather than make every caller
 * compensate, this module-level sweep reconciles storage against the database for all modules at once.
 *
 * <p>Only files older than {@link #MINIMUM_AGE} are considered, so an upload whose row is still committing is
 * never mistaken for an orphan. A full day rather than the original hour: the sweep deletes for good, an
 * orphan costs pennies per day, and the widest write path (a register-excursion transaction uploading many
 * files) has no legitimate reason to straddle an hour — but a paused deploy or a wall-clock jump might.
 *
 * <p>The {@link #MASS_DELETE_FUSE} is the "the diff itself is wrong" guard: orphans trickle in ones and tens,
 * so hundreds at once means a broken key-space assumption (a store reporting a foreign subtree, an empty
 * referenced-keys read) — and the correct response to "delete half the bucket?" is to refuse loudly, not
 * comply. Enabled by default ({@code media.sweepers.enabled}, env {@code MEDIA_SWEEPERS_ENABLED}); wherever
 * {@code stageAsync} runs, the recovery job is mandatory, and this sweep is its cleanup twin.
 *
 * <p>Accepted trade-offs (reviewed 2026-09-05): deletes are best-effort and not transactional with anything —
 * a failed delete is retried by the next run, and a file deleted twice is a no-op; the in-memory diff of all
 * referenced keys against all old storage keys is fine at this catalog's volumes (thousands of objects) and
 * would need paging only for a store with millions.
 */
@Component
@ConditionalOnProperty(name = "media.sweepers.enabled", havingValue = "true")
class OrphanedMediaSweeper implements CronJob {

    private static final Logger log = LoggerFactory.getLogger(OrphanedMediaSweeper.class);

    /** Grace period: only files at least this old are eligible, so in-flight uploads are never swept. */
    private static final Duration MINIMUM_AGE = Duration.ofHours(24);

    /** More orphans than this in one run means the diff is broken, not that the volume is dirty — abort. */
    private static final int MASS_DELETE_FUSE = 500;

    private final MediaStorage storage;
    private final MediaRepository repository;

    OrphanedMediaSweeper(MediaStorage storage, MediaRepository repository) {
        this.storage = storage;
        this.repository = repository;
    }

    @Override
    public String name() {
        return "orphaned-media-sweep";
    }

    @Override
    public void run() {
        Set<String> orphans = storage.keysOlderThan(MINIMUM_AGE);
        orphans.removeAll(repository.allReferencedStorageKeys());
        if (orphans.isEmpty()) {
            return;
        }
        if (orphans.size() > MASS_DELETE_FUSE) {
            log.error("Orphaned media sweep: {} objects look unreferenced — more than the {} fuse. That is a "
                            + "broken diff (key-space or referenced-keys read), not a dirty volume; deleting "
                            + "NOTHING. Investigate before re-running.",
                    orphans.size(), MASS_DELETE_FUSE);
            return;
        }
        log.info("Orphaned media sweep: deleting {} unreferenced storage object(s)", orphans.size());
        for (String key : orphans) {
            try {
                storage.delete(key);
            } catch (RuntimeException e) {
                // Best-effort: one failed delete must not abort the rest of the sweep.
                log.warn("Orphaned media sweep: failed to delete '{}'", key, e);
            }
        }
    }
}
