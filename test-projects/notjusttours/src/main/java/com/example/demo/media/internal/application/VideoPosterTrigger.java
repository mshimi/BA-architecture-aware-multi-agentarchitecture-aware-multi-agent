package com.example.demo.media.internal.application;

import com.example.demo.media.MediaEvent;
import java.util.UUID;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.core.task.TaskExecutor;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;

/**
 * Kicks off background video-poster generation once a media row is durably committed — the video sibling of
 * {@link MediaRenditionTrigger}.
 *
 * <p>Listens for {@link MediaEvent.Created} <em>after commit</em> (so the row is visible to the worker thread
 * even when the upload ran inside a larger transaction) and hands the work to {@link VideoPosterProcessor} on a
 * background {@link TaskExecutor} thread. {@link VideoPosterProcessor#generatePoster} no-ops for non-video media,
 * so it is safe to trigger for every {@code Created} event — including the poster image the processor itself
 * creates (which is an image, not a video, and so is skipped).
 */
@Component
class VideoPosterTrigger {

    private final TaskExecutor taskExecutor;
    private final VideoPosterProcessor posterProcessor;

    // The bounded media pool (see MediaProcessingConfig) — poster grabs decode video frames.
    VideoPosterTrigger(@Qualifier("mediaProcessingExecutor") TaskExecutor taskExecutor,
                       VideoPosterProcessor posterProcessor) {
        this.taskExecutor = taskExecutor;
        this.posterProcessor = posterProcessor;
    }

    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    void onMediaCreated(MediaEvent.Created event) {
        UUID mediaId = UUID.fromString(event.mediaId());
        taskExecutor.execute(() -> posterProcessor.generatePoster(mediaId));
    }
}
