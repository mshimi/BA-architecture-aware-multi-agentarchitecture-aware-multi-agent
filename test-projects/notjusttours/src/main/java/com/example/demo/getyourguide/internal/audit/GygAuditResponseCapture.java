package com.example.demo.getyourguide.internal.audit;

import jakarta.servlet.ServletOutputStream;
import jakarta.servlet.WriteListener;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.servlet.http.HttpServletResponseWrapper;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.OutputStream;
import java.io.OutputStreamWriter;
import java.io.PrintWriter;
import java.io.Writer;

/** A bounded tee, not a buffering response: bytes still go directly to the original response. */
final class GygAuditResponseCapture extends HttpServletResponseWrapper {
    static final int LIMIT = 64 * 1024;
    private final ByteArrayOutputStream captured = new ByteArrayOutputStream();
    private long observed;
    private ServletOutputStream stream;
    private PrintWriter writer;
    private Writer mirror;

    GygAuditResponseCapture(HttpServletResponse response) { super(response); }

    private final OutputStream copy = new OutputStream() {
        @Override public void write(int value) {
            if (captured.size() < LIMIT) captured.write(value);
            observed++;
        }
        @Override public void write(byte[] bytes, int offset, int length) {
            captured.write(bytes, offset, Math.min(length, LIMIT - captured.size()));
            observed += length;
        }
    };

    @Override public ServletOutputStream getOutputStream() throws IOException {
        if (writer != null) throw new IllegalStateException("getWriter already called");
        if (stream == null) {
            var delegate = super.getOutputStream();
            stream = new ServletOutputStream() {
                @Override public void write(int value) throws IOException { delegate.write(value); copy.write(value); }
                @Override public void write(byte[] bytes, int offset, int length) throws IOException {
                    delegate.write(bytes, offset, length); copy.write(bytes, offset, length);
                }
                @Override public void flush() throws IOException { delegate.flush(); }
                @Override public void close() throws IOException { delegate.close(); }
                @Override public boolean isReady() { return delegate.isReady(); }
                @Override public void setWriteListener(WriteListener listener) { delegate.setWriteListener(listener); }
            };
        }
        return stream;
    }

    @Override public PrintWriter getWriter() throws IOException {
        if (stream != null) throw new IllegalStateException("getOutputStream already called");
        if (writer == null) {
            var delegate = super.getWriter();
            mirror = new OutputStreamWriter(copy, getCharacterEncoding());
            writer = new PrintWriter(new Writer() {
                @Override public void write(char[] chars, int offset, int length) throws IOException {
                    delegate.write(chars, offset, length); mirror.write(chars, offset, length);
                }
                @Override public void flush() throws IOException { delegate.flush(); mirror.flush(); }
                @Override public void close() throws IOException { delegate.close(); mirror.close(); }
            }) {
                @Override public boolean checkError() { return super.checkError() || delegate.checkError(); }
            };
        }
        return writer;
    }

    @Override public void flushBuffer() throws IOException {
        if (writer != null) writer.flush();
        super.flushBuffer();
    }

    @Override public void resetBuffer() {
        super.resetBuffer();
        clearCapture();
    }

    @Override public void reset() {
        super.reset();
        clearCapture();
        writer = null; mirror = null; stream = null;
    }

    private void clearCapture() {
        finishCapture();
        captured.reset(); observed = 0;
    }

    void finishCapture() {
        // Only flush the mirror; never commit the real response just to inspect it.
        if (mirror != null) {
            try { mirror.flush(); } catch (IOException ignored) { /* bounded memory target */ }
        }
    }

    byte[] bytes() { return captured.toByteArray(); }
    long observedBytes() { return observed; }
}
