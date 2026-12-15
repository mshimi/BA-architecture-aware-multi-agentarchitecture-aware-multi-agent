package com.example.demo.media.internal.application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.util.UUID;
import com.example.demo.media.MediaType;
import com.example.demo.media.internal.domain.Media;
import com.example.demo.media.internal.domain.MediaAccess;
import com.example.demo.media.internal.domain.MediaOwner;
import com.example.demo.media.internal.domain.MediaRepository;
import com.example.demo.media.internal.domain.StoredFile;
import com.example.demo.media.internal.domain.VideoPosterExtractor;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

/**
 * The safety net for fire-and-forget post-processing: unfinished work (an image with no renditions, a video
 * with no poster) is re-run, bounded by an age window so a first attempt still in flight is left alone and an
 * ancient failure is not retried forever, and undecodable videos are never retried at all.
 */
class MediaProcessingReconcileJobTest {

    private final MediaRepository repository = mock(MediaRepository.class);
    private final MediaPostProcessor postProcessor = mock(MediaPostProcessor.class);
    private final VideoPosterProcessor posterProcessor = mock(VideoPosterProcessor.class);
    private final VideoPosterExtractor posterExtractor = mock(VideoPosterExtractor.class);

    private final MediaProcessingReconcileJob job =
            new MediaProcessingReconcileJob(repository, postProcessor, posterProcessor, posterExtractor, java.time.Clock.systemUTC());

    private static Media image() {
        return Media.of(UUID.randomUUID(), MediaType.IMAGE, new MediaOwner("excursion", "e1"),
                new StoredFile("original-key", "image/jpeg", 100), MediaAccess.publicAccess());
    }

    private static Media video(String mimeType) {
        return Media.of(UUID.randomUUID(), MediaType.VIDEO, new MediaOwner("excursion", "e1"),
                new StoredFile("video-key", mimeType, 100), MediaAccess.publicAccess());
    }

    @Test
    void regeneratesRenditionsForImagesThatNeverFinished() {
        Media stuck = image();
        when(repository.findImagesWithoutRenditions(any(), any(), anyInt())).thenReturn(List.of(stuck));
        when(repository.findVideosWithoutPoster(any(), any(), anyInt())).thenReturn(List.of());

        job.reconcile();

        verify(postProcessor).generateRenditions(stuck.id());
    }

    @Test
    void regeneratesPostersForDecodableVideosOnly() {
        Media decodable = video("video/mp4");
        Media undecodable = video("video/webm");
        when(repository.findImagesWithoutRenditions(any(), any(), anyInt())).thenReturn(List.of());
        when(repository.findVideosWithoutPoster(any(), any(), anyInt()))
                .thenReturn(List.of(decodable, undecodable));
        when(posterExtractor.supports("video/mp4")).thenReturn(true);
        when(posterExtractor.supports("video/webm")).thenReturn(false);

        job.reconcile();

        verify(posterProcessor).generatePoster(decodable.id());
        // WebM can never yield a poster here — retrying it every 20 minutes forever would be pure waste.
        verify(posterProcessor, never()).generatePoster(undecodable.id());
    }

    @Test
    void queriesOnlyTheRetryWindow() {
        when(repository.findImagesWithoutRenditions(any(), any(), anyInt())).thenReturn(List.of());
        when(repository.findVideosWithoutPoster(any(), any(), anyInt())).thenReturn(List.of());
        Instant before = Instant.now();

        job.reconcile();

        ArgumentCaptor<Instant> notBefore = ArgumentCaptor.forClass(Instant.class);
        ArgumentCaptor<Instant> notAfter = ArgumentCaptor.forClass(Instant.class);
        ArgumentCaptor<Integer> limit = ArgumentCaptor.forClass(Integer.class);
        verify(repository).findImagesWithoutRenditions(notBefore.capture(), notAfter.capture(), limit.capture());

        // Too new to touch (a first attempt may still be running) …
        assertThat(notAfter.getValue()).isBefore(before.minus(Duration.ofMinutes(10)));
        // … and too old to keep retrying.
        assertThat(notBefore.getValue()).isBefore(before.minus(Duration.ofDays(6)));
        assertThat(notBefore.getValue()).isBefore(notAfter.getValue());
        // Batched, so a backlog drains across runs instead of flooding the executor.
        assertThat(limit.getValue()).isPositive();
    }

    @Test
    void oneFailureDoesNotStopTheRestOfTheBatch() {
        Media failing = image();
        Media healthy = image();
        when(repository.findImagesWithoutRenditions(any(), any(), anyInt()))
                .thenReturn(List.of(failing, healthy));
        when(repository.findVideosWithoutPoster(any(), any(), anyInt())).thenReturn(List.of());
        doThrow(new IllegalStateException("storage down")).when(postProcessor).generateRenditions(failing.id());

        job.reconcile();

        verify(postProcessor).generateRenditions(healthy.id()); // the batch continues past the failure
    }
}
