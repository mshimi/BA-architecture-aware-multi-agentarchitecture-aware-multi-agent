package com.example.demo.media.internal.application;

import com.example.demo.media.MediaEvent;
import java.util.UUID;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.core.task.TaskExecutor;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;

/**
 * Runs the rendition <em>repair</em> check once a media row is durably committed.
 *
 * <p>Listens for {@link MediaEvent.Created} <em>after commit</em>, then hands the work to
 * {@link MediaPostProcessor} on a background {@link TaskExecutor} thread. Reacting after commit (rather than
 * submitting from the upload handler directly) is what makes this correct when the upload runs inside a larger
 * transaction — e.g. registering an excursion: the media row is only visible to the worker thread once that outer
 * transaction commits.
 *
 * <p>Since renditions are now generated synchronously during upload, for an ordinary image this finds the work
 * already done and returns after a single lookup. It still fires for every {@code Created} event because that is
 * what covers the staged-upload route, where nothing has rendered anything yet — and because
 * {@link MediaPostProcessor#generateRenditions} is a no-op for anything already complete or not an image, letting
 * it run unconditionally is cheaper than teaching this listener which route created the row.
 */
@Component
class MediaRenditionTrigger {

    private final TaskExecutor taskExecutor;
    private final MediaPostProcessor postProcessor;

    // The bounded media pool, not the general app executor: decodes are CPU/memory-heavy and a burst of
    // uploads must not crowd out every other async task (see MediaProcessingConfig).
    MediaRenditionTrigger(@Qualifier("mediaProcessingExecutor") TaskExecutor taskExecutor,
                          MediaPostProcessor postProcessor) {
        this.taskExecutor = taskExecutor;
        this.postProcessor = postProcessor;
    }

    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    void onMediaCreated(MediaEvent.Created event) {
        UUID mediaId = UUID.fromString(event.mediaId());
        taskExecutor.execute(() -> postProcessor.generateRenditions(mediaId));
    }
}
