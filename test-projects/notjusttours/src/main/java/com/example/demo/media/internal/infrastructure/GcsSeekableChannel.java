package com.example.demo.media.internal.infrastructure;

import com.google.cloud.ReadChannel;
import com.google.cloud.storage.BlobId;
import com.google.cloud.storage.Storage;
import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.channels.ClosedChannelException;
import java.nio.channels.NonWritableChannelException;
import java.nio.channels.SeekableByteChannel;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * A read-only {@link SeekableByteChannel} over a Cloud Storage object, so a reader that jumps around does not have
 * to have the whole object copied somewhere local first.
 *
 * <p>This exists for video poster extraction. A demuxer looks for the container index before decoding anything, and
 * in an MP4 that index sits at the start or the end depending on how the file was written — a phone recording
 * usually puts it last. So "just read the first few megabytes" does not work, and the only alternative to seeking is
 * spooling the entire video to disk. On a container whose filesystem is memory, that means holding a 100 MB video in
 * RAM to take one frame out of it.
 *
 * <p><strong>Reads are cached in blocks</strong>, because a demuxer issues many small reads and each one reaching
 * storage would be its own HTTPS request — thousands of them, and slower than the copy this replaces. Whole blocks
 * are fetched and kept, most-recently-used first, so the traffic is a handful of requests covering the regions
 * actually touched. Memory is bounded by {@code blockSize × maxBlocks} regardless of how large the object is, which
 * is the entire point: a fixed budget instead of one proportional to the video.
 */
final class GcsSeekableChannel implements SeekableByteChannel {

    /** Big enough that a demuxer's scattered small reads mostly land in one fetch, small enough to stay cheap. */
    static final int DEFAULT_BLOCK_SIZE = 2 * 1024 * 1024;

    /** With the default block size, a ceiling of 16 MB held at once — however large the object is. */
    static final int DEFAULT_MAX_BLOCKS = 8;

    private final Storage storage;
    private final BlobId blob;
    private final long size;
    private final int blockSize;
    private final Map<Long, byte[]> blocks;

    private long position;
    private boolean open = true;

    GcsSeekableChannel(Storage storage, BlobId blob, long size) {
        this(storage, blob, size, DEFAULT_BLOCK_SIZE, DEFAULT_MAX_BLOCKS);
    }

    GcsSeekableChannel(Storage storage, BlobId blob, long size, int blockSize, int maxBlocks) {
        if (blockSize <= 0 || maxBlocks <= 0) {
            throw new IllegalArgumentException("blockSize and maxBlocks must be positive");
        }
        this.storage = storage;
        this.blob = blob;
        this.size = size;
        this.blockSize = blockSize;
        this.blocks = new LinkedHashMap<>(maxBlocks + 1, 0.75f, true) {
            @Override
            protected boolean removeEldestEntry(Map.Entry<Long, byte[]> eldest) {
                return size() > maxBlocks;
            }
        };
    }

    @Override
    public int read(ByteBuffer dst) throws IOException {
        ensureOpen();
        if (position >= size) {
            return -1;
        }
        int copied = 0;
        while (dst.hasRemaining() && position < size) {
            long index = position / blockSize;
            byte[] block = blockAt(index);
            int offset = (int) (position - index * (long) blockSize);
            if (offset >= block.length) {
                break; // short block at the end of the object
            }
            int n = Math.min(block.length - offset, dst.remaining());
            dst.put(block, offset, n);
            position += n;
            copied += n;
        }
        return copied == 0 ? -1 : copied;
    }

    /** The block covering {@code index}, fetched if it is not already held. */
    private byte[] blockAt(long index) throws IOException {
        byte[] cached = blocks.get(index);
        if (cached != null) {
            return cached;
        }
        long start = index * (long) blockSize;
        long end = Math.min(start + blockSize, size); // exclusive
        byte[] fetched = fetch(start, end);
        blocks.put(index, fetched);
        return fetched;
    }

    private byte[] fetch(long start, long end) throws IOException {
        int length = (int) (end - start);
        ByteBuffer buffer = ByteBuffer.allocate(length);
        try (ReadChannel reader = storage.reader(blob)) {
            reader.seek(start);
            reader.limit(end);
            while (buffer.hasRemaining() && reader.read(buffer) > 0) {
                // keep reading — one read call is not obliged to fill the buffer
            }
        }
        if (buffer.position() == length) {
            return buffer.array();
        }
        // A short read means the object is smaller than its recorded size; hand back only what really arrived.
        byte[] partial = new byte[buffer.position()];
        System.arraycopy(buffer.array(), 0, partial, 0, partial.length);
        return partial;
    }

    @Override
    public long position() throws IOException {
        ensureOpen();
        return position;
    }

    @Override
    public SeekableByteChannel position(long newPosition) throws IOException {
        ensureOpen();
        if (newPosition < 0) {
            throw new IllegalArgumentException("position must not be negative, got " + newPosition);
        }
        // Seeking past the end is legal and costs nothing: the next read simply reports EOF.
        this.position = newPosition;
        return this;
    }

    @Override
    public long size() throws IOException {
        ensureOpen();
        return size;
    }

    @Override
    public int write(ByteBuffer src) {
        throw new NonWritableChannelException();
    }

    @Override
    public SeekableByteChannel truncate(long newSize) {
        throw new NonWritableChannelException();
    }

    @Override
    public boolean isOpen() {
        return open;
    }

    @Override
    public void close() {
        open = false;
        blocks.clear(); // let the cached blocks go as soon as the reader is done with them
    }

    private void ensureOpen() throws IOException {
        if (!open) {
            throw new ClosedChannelException();
        }
    }
}
