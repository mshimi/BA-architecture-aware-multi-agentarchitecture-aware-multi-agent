package com.example.demo.media;

import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.UncheckedIOException;
import javax.imageio.ImageIO;

/**
 * Real, decodable image bytes for tests that upload one.
 *
 * <p>Needed because an image upload now renders its renditions synchronously, so a placeholder like
 * {@code new byte[]{1, 2, 3, 4}} labelled {@code image/png} is rejected with a 400 rather than accepted and left
 * without renditions. That is the intended behaviour — a media id must never exist with only some of its objects
 * addressable — so tests have to supply something the decoder accepts.
 *
 * <p>Shared rather than copied per test: four near-identical private helpers had already accumulated.
 */
public final class TestImages {

    /** A 16×16 PNG — the smallest thing that is unambiguously a real image. */
    public static final byte[] PNG = encode("png", 16, 16);

    /** A 16×16 JPEG. */
    public static final byte[] JPEG = encode("jpg", 16, 16);

    private TestImages() {
    }

    /** An encoded blank image of the given size — use a large one to exercise the resize path. */
    public static byte[] encode(String format, int width, int height) {
        try {
            BufferedImage image = new BufferedImage(width, height, BufferedImage.TYPE_INT_RGB);
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            if (!ImageIO.write(image, format, out)) {
                throw new IllegalStateException("no ImageIO writer for " + format);
            }
            return out.toByteArray();
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }
}
