package com.example.demo.media.internal.infrastructure;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.when;

import com.google.cloud.ReadChannel;
import com.google.cloud.RestorableState;
import com.google.cloud.storage.BlobId;
import com.google.cloud.storage.Storage;
import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.channels.ClosedChannelException;
import java.nio.channels.NonWritableChannelException;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

/**
 * The block-caching seekable view over a Cloud Storage object.
 *
 * <p>Worth testing closely because it is the one place where correctness is not obvious from reading it, and because
 * a video frame decodes correctly or not at all — a subtle off-by-one in block arithmetic surfaces as "posters
 * stopped working", with nothing useful in a log. The fake below records every ranged fetch, so the tests can assert
 * both that the bytes are right and that the traffic is sane.
 */
@ExtendWith(MockitoExtension.class)
class GcsSeekableChannelTest {

    @Mock
    Storage storage;

    private static final BlobId BLOB = BlobId.of("njt-public", "public/x/original");

    private byte[] object;
    private List<long[]> fetches;

    @BeforeEach
    void setUp() {
        object = new byte[1000];
        for (int i = 0; i < object.length; i++) {
            object[i] = (byte) (i % 251); // a pattern, so a misplaced offset shows up as wrong data
        }
        fetches = new ArrayList<>();
        // lenient: several tests here exist precisely to prove no fetch happens (seek past the end, write refused),
        // so an unused reader is the assertion, not an oversight.
        lenient().when(storage.reader(any(BlobId.class)))
                .thenAnswer(invocation -> new FakeReadChannel(object, fetches));
    }

    private GcsSeekableChannel channel(int blockSize, int maxBlocks) {
        return new GcsSeekableChannel(storage, BLOB, object.length, blockSize, maxBlocks);
    }

    private static byte[] readFully(GcsSeekableChannel channel, int length) throws IOException {
        ByteBuffer buffer = ByteBuffer.allocate(length);
        while (buffer.hasRemaining() && channel.read(buffer) > 0) {
            // keep going
        }
        byte[] out = new byte[buffer.position()];
        System.arraycopy(buffer.array(), 0, out, 0, out.length);
        return out;
    }

    @Test
    void readsTheWholeObjectCorrectlyAcrossBlockBoundaries() throws Exception {
        try (GcsSeekableChannel channel = channel(64, 4)) {
            assertThat(readFully(channel, object.length)).isEqualTo(object);
        }
    }

    /** The reason this class exists: jumping to the end of a file must not transfer everything before it. */
    @Test
    void seekingToTheEndFetchesOnlyTheEnd() throws Exception {
        try (GcsSeekableChannel channel = channel(100, 4)) {
            channel.position(950);
            byte[] tail = readFully(channel, 50);

            assertThat(tail).isEqualTo(java.util.Arrays.copyOfRange(object, 950, 1000));
            assertThat(fetches).hasSize(1);
            assertThat(fetches.get(0)[0]).isEqualTo(900); // just the block containing the tail
        }
    }

    /** A demuxer re-reads the same regions constantly; each one reaching storage would be its own HTTPS request. */
    @Test
    void repeatedReadsOfTheSameRegionFetchOnce() throws Exception {
        try (GcsSeekableChannel channel = channel(256, 4)) {
            for (int i = 0; i < 20; i++) {
                channel.position(10);
                readFully(channel, 20);
            }

            assertThat(fetches).hasSize(1);
        }
    }

    /** Memory is bounded by blockSize × maxBlocks whatever the object's size — the whole point over spooling. */
    @Test
    void theCacheEvictsRatherThanGrowingWithTheObject() throws Exception {
        try (GcsSeekableChannel channel = channel(100, 2)) {
            for (int block = 0; block < 10; block++) {
                channel.position(block * 100L);
                readFully(channel, 100);
            }
            int afterFirstPass = fetches.size();

            // Re-reading the earliest block must refetch: with room for two blocks it was long since evicted.
            channel.position(0);
            assertThat(readFully(channel, 100)).isEqualTo(java.util.Arrays.copyOfRange(object, 0, 100));
            assertThat(fetches).hasSizeGreaterThan(afterFirstPass);
        }
    }

    @Test
    void readingAtTheEndReportsEndOfStream() throws Exception {
        try (GcsSeekableChannel channel = channel(64, 4)) {
            channel.position(object.length);

            assertThat(channel.read(ByteBuffer.allocate(10))).isEqualTo(-1);
        }
    }

    /** Seeking beyond the end is legal — the next read simply reports EOF rather than failing. */
    @Test
    void seekingPastTheEndIsAllowedAndReadsNothing() throws Exception {
        try (GcsSeekableChannel channel = channel(64, 4)) {
            channel.position(object.length + 5_000);

            assertThat(channel.read(ByteBuffer.allocate(10))).isEqualTo(-1);
            assertThat(fetches).isEmpty(); // and it does not go looking for a block that cannot exist
        }
    }

    @Test
    void aFinalPartialBlockIsHandledRatherThanOverrunning() throws Exception {
        // 1000 bytes with 300-byte blocks leaves a 100-byte tail.
        try (GcsSeekableChannel channel = channel(300, 4)) {
            channel.position(900);

            assertThat(readFully(channel, 300)).hasSize(100);
        }
    }

    @Test
    void positionAndSizeAreReported() throws Exception {
        try (GcsSeekableChannel channel = channel(64, 4)) {
            assertThat(channel.size()).isEqualTo(1000);
            assertThat(channel.position()).isZero();

            readFully(channel, 30);

            assertThat(channel.position()).isEqualTo(30);
        }
    }

    @Test
    void aNegativePositionIsRejected() throws Exception {
        try (GcsSeekableChannel channel = channel(64, 4)) {
            assertThatThrownBy(() -> channel.position(-1)).isInstanceOf(IllegalArgumentException.class);
        }
    }

    /** Read-only by construction: a decoder that tried to write would corrupt stored media. */
    @Test
    void writesAreRefused() throws Exception {
        try (GcsSeekableChannel channel = channel(64, 4)) {
            assertThatThrownBy(() -> channel.write(ByteBuffer.allocate(1)))
                    .isInstanceOf(NonWritableChannelException.class);
            assertThatThrownBy(() -> channel.truncate(10)).isInstanceOf(NonWritableChannelException.class);
        }
    }

    @Test
    void useAfterCloseIsRefusedAndTheCacheIsReleased() throws Exception {
        GcsSeekableChannel channel = channel(64, 4);
        readFully(channel, 100);
        channel.close();

        assertThat(channel.isOpen()).isFalse();
        assertThatThrownBy(() -> channel.read(ByteBuffer.allocate(1))).isInstanceOf(ClosedChannelException.class);
    }

    /** In-memory stand-in for GCS's ranged reader, recording the ranges asked for. */
    private static final class FakeReadChannel implements ReadChannel {

        private final byte[] object;
        private final List<long[]> fetches;
        private long position;
        private long limit = Long.MAX_VALUE;
        private boolean open = true;
        private boolean recorded;

        FakeReadChannel(byte[] object, List<long[]> fetches) {
            this.object = object;
            this.fetches = fetches;
        }

        @Override
        public int read(ByteBuffer dst) {
            if (!recorded) {
                fetches.add(new long[] {position, limit});
                recorded = true;
            }
            long end = Math.min(limit, object.length);
            if (position >= end) {
                return -1;
            }
            int n = (int) Math.min(dst.remaining(), end - position);
            dst.put(object, (int) position, n);
            position += n;
            return n;
        }

        @Override
        public void seek(long newPosition) {
            this.position = newPosition;
        }

        @Override
        public ReadChannel limit(long newLimit) {
            this.limit = newLimit;
            return this;
        }

        @Override
        public long limit() {
            return limit;
        }

        @Override
        public void setChunkSize(int chunkSize) {
            // irrelevant to this fake
        }

        @Override
        public RestorableState<ReadChannel> capture() {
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
