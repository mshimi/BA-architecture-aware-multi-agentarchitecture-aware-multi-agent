package com.example.demo.media.internal.application;

import com.example.demo.media.internal.domain.Media;
import com.example.demo.media.internal.domain.MediaRepository;
import com.example.demo.media.internal.domain.VideoPosterExtractor;
import com.example.demo.shared.cron.CronJob;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

/**
 * Safety net for the fire-and-forget post-processing path: re-runs rendition and poster generation for media
 * whose background attempt never completed.
 *
 * <p>{@link MediaRenditionTrigger} and {@link VideoPosterTrigger} hand their work to a {@code TaskExecutor}
 * with no completion tracking, so a crash between commit and completion, an executor rejection, or any
 * processing failure leaves an image permanently without renditions or a video without a cover — and nothing
 * re-runs it. This job closes that gap by reconciling against the durable state: an IMAGE row with no
 * renditions, or a VIDEO row with no poster, is by definition unfinished work.
 *
 * <p>Retries are bounded on three axes so the job cannot become a growing, futile workload:
 * <ul>
 *   <li><strong>Not too new</strong> ({@link #MIN_AGE}) — a first attempt still in flight is left alone. Both
 *       processors are idempotent anyway, so an overlap would be harmless, just wasteful.</li>
 *   <li><strong>Not too old</strong> ({@link #MAX_AGE}) — media that has failed for this long is not going to
 *       succeed on its own; it stays uncovered and is left to an operator rather than retried forever.</li>
 *   <li><strong>Bounded batch</strong> ({@link #BATCH_LIMIT}) — a backlog is drained across runs instead of in
 *       one burst that would saturate the executor.</li>
 * </ul>
 *
 * <p>Videos whose container this deployment's {@link VideoPosterExtractor} cannot decode at all (e.g. WebM)
 * are skipped: they will never produce a poster, so retrying them is pure waste. A decodable video that simply
 * failed is retried.
 *
 * <p>Unlike the sweepers, this job only <em>creates</em> missing derivatives — it never deletes anything — so
 * it is enabled by default. Set {@code media.reconcile.enabled=false} to turn it off.
 */
@Component
@ConditionalOnProperty(name = "media.reconcile.enabled", havingValue = "true", matchIfMissing = true)
class MediaProcessingReconcileJob implements CronJob {

    private static final Logger log = LoggerFactory.getLogger(MediaProcessingReconcileJob.class);

    /** Leave a first background attempt alone for this long before treating the media as unfinished. */
    private static final Duration MIN_AGE = Duration.ofMinutes(15);

    /** Stop retrying media that has been failing this long — it needs an operator, not another attempt. */
    private static final Duration MAX_AGE = Duration.ofDays(7);

    /** Most items of each kind per run, so a backlog drains gradually instead of flooding the executor. */
    private static final int BATCH_LIMIT = 50;

    private final MediaRepository repository;
    private final MediaPostProcessor postProcessor;
    private final VideoPosterProcessor posterProcessor;
    private final VideoPosterExtractor posterExtractor;

    private final java.time.Clock clock;

    MediaProcessingReconcileJob(MediaRepository repository, MediaPostProcessor postProcessor,
            VideoPosterProcessor posterProcessor, VideoPosterExtractor posterExtractor,
            java.time.Clock clock) {
        this.repository = repository;
        this.postProcessor = postProcessor;
        this.posterProcessor = posterProcessor;
        this.posterExtractor = posterExtractor;
        this.clock = clock;
    }

    @Override
    public String name() {
        return "media-reconcile";
    }

    // Every 20 minutes (the media-reconcile Cloud Scheduler cron): often enough that a missed rendition is
    // repaired well within a browsing session. run() delegates — MediaProcessingReconcileJobTest exercises
    // reconcile() directly.
    @Override
    public void run() {
        reconcile();
    }

    void reconcile() {
        Instant now = Instant.now();
        Instant notBefore = now.minus(MAX_AGE);
        Instant notAfter = now.minus(MIN_AGE);

        reprocessImages(notBefore, notAfter);
        reprocessVideos(notBefore, notAfter);
    }

    private void reprocessImages(Instant notBefore, Instant notAfter) {
        List<Media> unfinished = repository.findImagesWithoutRenditions(notBefore, notAfter, BATCH_LIMIT);
        if (unfinished.isEmpty()) {
            return;
        }
        log.info("Media reconcile: regenerating renditions for {} image(s)", unfinished.size());
        for (Media image : unfinished) {
            try {
                postProcessor.generateRenditions(image.id());
            } catch (RuntimeException e) {
                // Best-effort: keep going; this one is retried next run until MAX_AGE.
                log.warn("Media reconcile: rendition generation failed again for {}", image.id(), e);
            }
        }
    }

    private void reprocessVideos(Instant notBefore, Instant notAfter) {
        List<Media> uncovered = repository.findVideosWithoutPoster(notBefore, notAfter, BATCH_LIMIT).stream()
                .filter(video -> posterExtractor.supports(video.original().mimeType()))
                .toList();
        if (uncovered.isEmpty()) {
            return;
        }
        log.info("Media reconcile: regenerating posters for {} video(s)", uncovered.size());
        for (Media video : uncovered) {
            try {
                posterProcessor.generatePoster(video.id());
            } catch (RuntimeException e) {
                log.warn("Media reconcile: poster generation failed again for {}", video.id(), e);
            }
        }
    }
}
