package com.example.demo.media.internal.infrastructure;

import java.io.FilterInputStream;
import java.io.IOException;
import java.io.InputStream;

/**
 * Wraps a stream so it yields at most {@code limit} bytes then reports EOF — bounding a range read to its
 * requested length without loading it into memory. Closing it closes the underlying stream.
 *
 * <p>Shared by every {@link com.example.demo.media.internal.domain.MediaStorage} adapter: each one needs the same
 * guarantee that {@code openRange} hands back exactly the requested slice, however it seeks to the start.
 */
final class BoundedInputStream extends FilterInputStream {

    private long remaining;

    BoundedInputStream(InputStream in, long limit) {
        super(in);
        this.remaining = limit;
    }

    @Override
    public int read() throws IOException {
        if (remaining <= 0) {
            return -1;
        }
        int b = super.read();
        if (b >= 0) {
            remaining--;
        }
        return b;
    }

    @Override
    public int read(byte[] b, int off, int len) throws IOException {
        if (remaining <= 0) {
            return -1;
        }
        int toRead = (int) Math.min(len, remaining);
        int read = super.read(b, off, toRead);
        if (read > 0) {
            remaining -= read;
        }
        return read;
    }

    @Override
    public int available() throws IOException {
        return (int) Math.min(super.available(), remaining);
    }
}
