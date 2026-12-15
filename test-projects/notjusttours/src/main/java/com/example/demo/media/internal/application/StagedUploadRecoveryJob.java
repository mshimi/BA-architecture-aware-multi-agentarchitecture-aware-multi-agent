package com.example.demo.media.internal.application;

import com.example.demo.media.internal.domain.StagedUpload;
import com.example.demo.media.internal.domain.StagedUploadRepository;
import com.example.demo.shared.cron.CronJob;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

/**
 * Safety net for the fire-and-forget upload path: re-processes staged uploads that were never finished — e.g.
 * because the app restarted between staging and processing, or a background attempt failed. Because the bytes
 * and the {@link StagedUpload} row are durable, retrying here guarantees a staged image is eventually
 * materialised and never silently lost.
 *
 * <p>Only entries older than {@link #MIN_AGE} are retried, so an upload that is merely mid-flight on its first
 * background attempt is not double-processed (and {@link StagedUploadProcessor#process} is idempotent anyway).
 *
 * <p>Enabled by default ({@code media.sweepers.enabled}, env {@code MEDIA_SWEEPERS_ENABLED}) — wherever
 * {@code stageAsync} runs, this job is mandatory: without it a crash between staging and processing loses the
 * upload silently. Runs every 10 minutes ({@code staged-upload-recovery}); {@link #MIN_AGE} of five minutes
 * only keeps it off a first attempt still in flight. Orphaned staging <em>files</em> with no row (rare, from
 * a failed post-commit delete) are not swept here — nor by the orphan sweep, which deliberately skips the
 * staging subtree; they are the accepted dust of the design.
 */
@Component
@ConditionalOnProperty(name = "media.sweepers.enabled", havingValue = "true")
class StagedUploadRecoveryJob implements CronJob {

    private static final Logger log = LoggerFactory.getLogger(StagedUploadRecoveryJob.class);

    /** Only retry uploads staged at least this long ago, to avoid racing a first attempt still in progress. */
    private static final Duration MIN_AGE = Duration.ofMinutes(5);

    private final StagedUploadRepository stagingRepository;
    private final java.time.Clock clock;
    private final StagedUploadProcessor processor;

    StagedUploadRecoveryJob(StagedUploadRepository stagingRepository, StagedUploadProcessor processor, java.time.Clock clock) {
        this.clock = clock;
        this.stagingRepository = stagingRepository;
        this.processor = processor;
    }

    @Override
    public String name() {
        return "staged-upload-recovery";
    }

    @Override
    public void run() {
        List<StagedUpload> stragglers = stagingRepository.findStagedBefore(clock.instant().minus(MIN_AGE));
        if (stragglers.isEmpty()) {
            return;
        }
        log.info("Staged-upload recovery: re-processing {} unfinished upload(s)", stragglers.size());
        for (StagedUpload staged : stragglers) {
            try {
                processor.process(staged.id());
            } catch (RuntimeException e) {
                // Best-effort: keep going; this entry stays staged and will be retried next run.
                log.warn("Staged-upload recovery: failed to process {}", staged.id(), e);
            }
        }
    }
}
