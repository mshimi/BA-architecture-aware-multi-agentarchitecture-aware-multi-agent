package com.example.demo.media.internal.infrastructure;

import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.channels.NonWritableChannelException;

/**
 * Presents a {@link java.nio.channels.SeekableByteChannel} as JCodec's own {@code SeekableByteChannel}.
 *
 * <p>The two interfaces describe the same thing and differ only in spelling — JCodec predates settling on the JDK
 * type and declares {@code setPosition} where the JDK says {@code position(long)}. Adapting here keeps the codec's
 * vocabulary out of the storage port, so nothing outside this package knows which decoder is in use.
 */
final class JCodecChannel implements org.jcodec.common.io.SeekableByteChannel {

    private final java.nio.channels.SeekableByteChannel delegate;

    JCodecChannel(java.nio.channels.SeekableByteChannel delegate) {
        this.delegate = delegate;
    }

    @Override
    public long position() throws IOException {
        return delegate.position();
    }

    @Override
    public org.jcodec.common.io.SeekableByteChannel setPosition(long newPosition) throws IOException {
        delegate.position(newPosition);
        return this;
    }

    @Override
    public long size() throws IOException {
        return delegate.size();
    }

    @Override
    public org.jcodec.common.io.SeekableByteChannel truncate(long size) {
        throw new NonWritableChannelException();
    }

    @Override
    public int read(ByteBuffer dst) throws IOException {
        return delegate.read(dst);
    }

    @Override
    public int write(ByteBuffer src) {
        throw new NonWritableChannelException();
    }

    @Override
    public boolean isOpen() {
        return delegate.isOpen();
    }

    @Override
    public void close() throws IOException {
        delegate.close();
    }
}
