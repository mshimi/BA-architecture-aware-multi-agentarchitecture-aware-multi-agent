package com.example.demo.fulfilment.internal.infrastructure.voucher;

import com.openhtmltopdf.extend.FSStream;
import com.openhtmltopdf.extend.FSStreamFactory;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.Reader;
import java.io.UncheckedIOException;

/**
 * Resolves the {@code njt:} URLs in the voucher's markup to bytes already in hand.
 *
 * <p>The images could be inlined as {@code data:} URIs instead. This is better for two reasons: base64 inflates
 * every byte by a third inside an already-large HTML string, and {@code <img src="njt:qr"/>} says what it is
 * where a 20 KB blob of base64 says nothing.
 *
 * <p>Two images: the render's own QR code, and the brand lockup for the header band. The lockup is a bundled
 * asset, not the company logo the admin uploads under Content — that one is the colour version, drawn for white
 * paper (emails, the storefront), and the band is navy. What sits on navy is the white lockup, and it ships with
 * the renderer for the same reason the QR badge and the fonts do: it is part of how this document is drawn, read
 * once at class load so a packaging mistake fails at boot rather than on a customer's first download.
 *
 * <p>One instance per render, holding that render's QR — the factory is registered on the builder, and the
 * builder is per-document, so there is no shared mutable state and nothing to clean up.
 */
final class VoucherAssetStreams implements FSStreamFactory {

    static final String PROTOCOL = "njt";
    static final String QR = "njt:qr";
    static final String LOGO = "njt:logo";

    private static final String LOGO_PATH = "/voucher/njt-logo-white.png";
    private static final byte[] LOGO_BYTES = loadLogo();

    private final byte[] qr;

    VoucherAssetStreams(byte[] qr) {
        this.qr = qr;
    }

    @Override
    public FSStream getUrl(String url) {
        byte[] bytes = switch (url) {
            case QR -> qr;
            case LOGO -> LOGO_BYTES;
            default -> null;
        };
        if (bytes == null) {
            // The renderer treats a null stream as a missing image and carries on. That is the right outcome:
            // a voucher with no QR (a cancelled booking) is still a valid voucher, and it must not fail over decoration.
            return null;
        }
        return new ByteArrayStream(bytes);
    }

    private static byte[] loadLogo() {
        try (InputStream in = VoucherAssetStreams.class.getResourceAsStream(LOGO_PATH)) {
            if (in == null) {
                throw new IllegalStateException("voucher: missing brand asset " + LOGO_PATH);
            }
            return in.readAllBytes();
        } catch (IOException e) {
            throw new UncheckedIOException("voucher: failed to read " + LOGO_PATH, e);
        }
    }

    /** A read-only view over one image. {@code getReader} is never called for binary content. */
    private record ByteArrayStream(byte[] bytes) implements FSStream {

        @Override
        public InputStream getStream() {
            return new ByteArrayInputStream(bytes);
        }

        @Override
        public Reader getReader() {
            throw new UnsupportedOperationException("voucher assets are binary — no character stream");
        }
    }
}
