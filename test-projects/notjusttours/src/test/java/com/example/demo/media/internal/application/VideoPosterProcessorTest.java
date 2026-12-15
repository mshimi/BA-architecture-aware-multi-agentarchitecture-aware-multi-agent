package com.example.demo.media.internal.application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.example.demo.media.MediaType;
import com.example.demo.media.internal.domain.Media;
import com.example.demo.media.internal.domain.MediaAccess;
import com.example.demo.media.internal.domain.MediaOwner;
import com.example.demo.media.internal.domain.MediaRepository;
import com.example.demo.media.internal.domain.MediaStorage;
import com.example.demo.media.internal.domain.StoredFile;
import com.example.demo.media.internal.domain.VideoPosterExtractor;
import java.nio.channels.SeekableByteChannel;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class VideoPosterProcessorTest {

    @Mock
    MediaRepository repository;
    @Mock
    MediaStorage storage;
    @Mock
    VideoPosterExtractor posterExtractor;

    private VideoPosterProcessor processor() {
        return new VideoPosterProcessor(repository, storage, posterExtractor);
    }

    /** A stand-in for the stored original: the processor only has to hand it to the extractor. */
    private static SeekableByteChannel seekable(byte[] bytes) {
        return new SeekableInMemoryChannel(bytes);
    }

    private static Media videoMedia() {
        return Media.of(UUID.randomUUID(), MediaType.VIDEO, 
                new MediaOwner("content", "hero"),
                new StoredFile("video-key", "video/mp4", 5000),
                MediaAccess.publicAccess());
    }

    @Test
    void extractsStoresAndLinksThePosterForAVideo() {
        Media video = videoMedia();
        when(repository.findById(video.id())).thenReturn(Optional.of(video));
        when(storage.openSeekable("video-key")).thenReturn(seekable("vid".getBytes()));
        when(posterExtractor.extractPoster(any(), eq("video/mp4")))
                .thenReturn(Optional.of(new VideoPosterExtractor.Poster(new byte[]{9}, "image/jpeg")));
        when(storage.store(any(), any(), any(), any())).thenReturn(new StoredFile("poster-key", "image/jpeg", 1));
        when(repository.save(any())).thenAnswer(invocation -> invocation.getArgument(0));

        processor().generatePoster(video.id());

        // The extracted frame was stored as an image, and the video now references a poster.
        verify(storage).store(any(), eq("image/jpeg"), any(), any());
        assertThat(video.posterImageId()).isNotNull();
        // Two saves: the poster image, then the video carrying the link.
        verify(repository, times(2)).save(any());
    }

    @Test
    void isIdempotentWhenAPosterAlreadyExists() {
        Media video = videoMedia();
        video.attachPoster(UUID.randomUUID());
        when(repository.findById(video.id())).thenReturn(Optional.of(video));

        processor().generatePoster(video.id());

        verify(posterExtractor, never()).extractPoster(any(), any());
        verify(storage, never()).store(any(), any(), any(), any());
        verify(repository, never()).save(any());
    }

    @Test
    void noOpWhenMediaIsNotAVideo() {
        Media image = Media.of(UUID.randomUUID(), MediaType.IMAGE, 
                new MediaOwner("excursion", "e1"),
                new StoredFile("image-key", "image/jpeg", 1),
                MediaAccess.publicAccess());
        when(repository.findById(image.id())).thenReturn(Optional.of(image));

        processor().generatePoster(image.id());

        verify(posterExtractor, never()).extractPoster(any(), any());
        verify(storage, never()).store(any(), any(), any(), any());
        verify(repository, never()).save(any());
    }

    @Test
    void leavesVideoUncoveredWhenTheFrameCannotBeDecoded() {
        Media video = videoMedia();
        when(repository.findById(video.id())).thenReturn(Optional.of(video));
        when(storage.openSeekable("video-key")).thenReturn(seekable("vid".getBytes()));
        when(posterExtractor.extractPoster(any(), any())).thenReturn(Optional.empty());

        processor().generatePoster(video.id());

        assertThat(video.posterImageId()).isNull();
        verify(storage, never()).store(any(), any(), any(), any());
        verify(repository, never()).save(any());
    }

    @Test
    void noOpWhenMediaIsGone() {
        UUID id = UUID.randomUUID();
        when(repository.findById(id)).thenReturn(Optional.empty());

        processor().generatePoster(id);

        verify(posterExtractor, never()).extractPoster(any(), any());
        verify(storage, never()).store(any(), any(), any(), any());
    }

    /** Minimal read-only {@link SeekableByteChannel} over a byte array. */
    private static final class SeekableInMemoryChannel implements SeekableByteChannel {

        private final byte[] bytes;
        private long position;
        private boolean open = true;

        SeekableInMemoryChannel(byte[] bytes) {
            this.bytes = bytes;
        }

        @Override
        public int read(java.nio.ByteBuffer dst) {
            if (position >= bytes.length) {
                return -1;
            }
            int n = (int) Math.min(dst.remaining(), bytes.length - position);
            dst.put(bytes, (int) position, n);
            position += n;
            return n;
        }

        @Override
        public int write(java.nio.ByteBuffer src) {
            throw new UnsupportedOperationException();
        }

        @Override
        public long position() {
            return position;
        }

        @Override
        public SeekableByteChannel position(long newPosition) {
            this.position = newPosition;
            return this;
        }

        @Override
        public long size() {
            return bytes.length;
        }

        @Override
        public SeekableByteChannel truncate(long size) {
            throw new UnsupportedOperationException();
        }

        @Override
        public boolean isOpen() {
            return open;
        }

        @Override
        public void close() {
            open = false;
        }
    }
}
