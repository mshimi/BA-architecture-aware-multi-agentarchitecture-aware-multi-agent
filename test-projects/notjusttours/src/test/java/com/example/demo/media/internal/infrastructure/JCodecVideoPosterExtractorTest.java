package com.example.demo.media.internal.infrastructure;

import static org.assertj.core.api.Assertions.assertThat;

import com.example.demo.media.internal.domain.VideoPosterExtractor;
import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.channels.SeekableByteChannel;
import java.nio.charset.StandardCharsets;
import java.util.Optional;
import org.junit.jupiter.api.Test;

/**
 * {@link JCodecVideoPosterExtractor}'s graceful-degradation contract: rather than throwing, it returns empty for
 * input it cannot decode — a codec it doesn't support (WebM), a missing mime, or bytes that aren't a real video — so
 * a video upload never fails just because a cover couldn't be made. (Decoding a real H.264 frame is exercised
 * end-to-end rather than here, as it needs a genuine encoded sample.) Also covered: the decode-bomb budget policy,
 * and that nothing is copied anywhere to read a frame.
 */
class JCodecVideoPosterExtractorTest {

    private final JCodecVideoPosterExtractor extractor = new JCodecVideoPosterExtractor();

    @Test
    void returnsEmptyForAnUndecodableCodec() {
        Optional<VideoPosterExtractor.Poster> poster =
                extractor.extractPoster(channel(new byte[] {1, 2, 3}), "video/webm");

        assertThat(poster).isEmpty();
    }

    @Test
    void returnsEmptyForAMissingMimeType() {
        Optional<VideoPosterExtractor.Poster> poster = extractor.extractPoster(channel(new byte[] {1, 2, 3}), null);

        assertThat(poster).isEmpty();
    }

    @Test
    void returnsEmptyForBytesThatAreNotAValidVideo() {
        byte[] notAVideo = "this is definitely not an mp4 file".getBytes(StandardCharsets.UTF_8);

        Optional<VideoPosterExtractor.Poster> poster = extractor.extractPoster(channel(notAVideo), "video/mp4");

        assertThat(poster).isEmpty();
    }

    /**
     * A codec it does not support is refused without touching the source at all — which is what makes a WebM upload
     * cheap rather than a full transfer that ends in nothing.
     */
    @Test
    void anUnsupportedCodecIsRefusedWithoutReadingTheSource() {
        CountingChannel source = new CountingChannel(new byte[] {1, 2, 3});

        extractor.extractPoster(source, "video/webm");

        assertThat(source.reads).isZero();
    }

    @Test
    void decodeBudgetRefusesAbsurdRastersAndTrackCounts() {
        // A plausible 4K video passes.
        assertThat(JCodecVideoPosterExtractor.withinDecodeBudget(3840, 2160, 2)).isTrue();
        // A declared 50,000×50,000 frame (2.5 gigapixels in a tiny file) is a decode bomb.
        assertThat(JCodecVideoPosterExtractor.withinDecodeBudget(50_000, 50_000, 2)).isFalse();
        // Nonsense or hostile metadata: zero/negative dimensions, or thousands of declared tracks.
        assertThat(JCodecVideoPosterExtractor.withinDecodeBudget(0, 1080, 2)).isFalse();
        assertThat(JCodecVideoPosterExtractor.withinDecodeBudget(1920, -1, 2)).isFalse();
        assertThat(JCodecVideoPosterExtractor.withinDecodeBudget(1920, 1080, 4_000)).isFalse();
        assertThat(JCodecVideoPosterExtractor.withinDecodeBudget(1920, 1080, 0)).isFalse();
        // The budget edge itself is inclusive.
        assertThat(JCodecVideoPosterExtractor.withinDecodeBudget(8_000, 5_000, 16)).isTrue();
    }

    private static SeekableByteChannel channel(byte[] bytes) {
        return new CountingChannel(bytes);
    }

    /** An in-memory seekable source that records whether anything actually read from it. */
    private static final class CountingChannel implements SeekableByteChannel {

        private final byte[] bytes;
        private long position;
        private boolean open = true;
        int reads;

        CountingChannel(byte[] bytes) {
            this.bytes = bytes;
        }

        @Override
        public int read(ByteBuffer dst) {
            reads++;
            if (position >= bytes.length) {
                return -1;
            }
            int n = (int) Math.min(dst.remaining(), bytes.length - position);
            dst.put(bytes, (int) position, n);
            position += n;
            return n;
        }

        @Override
        public int write(ByteBuffer src) {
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
        public void close() throws IOException {
            open = false;
        }
    }
}
