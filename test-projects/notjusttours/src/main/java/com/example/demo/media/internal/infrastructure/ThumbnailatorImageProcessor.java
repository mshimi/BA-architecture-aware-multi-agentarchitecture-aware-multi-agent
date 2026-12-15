package com.example.demo.media.internal.infrastructure;

import com.example.demo.media.ImageVariant;
import com.example.demo.media.internal.domain.ImageProcessor;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.util.ArrayList;
import java.util.List;
import javax.imageio.ImageIO;
import javax.imageio.ImageReader;
import javax.imageio.stream.ImageInputStream;
import net.coobird.thumbnailator.Thumbnails;
import org.springframework.stereotype.Component;

/**
 * {@link ImageProcessor} backed by Thumbnailator (pure Java, no native deps). Resizes the source to
 * the three responsive widths, preserving aspect ratio.
 *
 * <p>Renditions are currently encoded as JPEG to avoid a native WebP dependency. The output format is
 * an implementation detail hidden behind this port — each rendition carries its own mime type, so
 * switching to WebP later (e.g. via a native encoder) is a one-class change with no caller impact.
 */
@Component
class ThumbnailatorImageProcessor implements ImageProcessor {

    private static final String OUTPUT_FORMAT = "jpg";
    private static final String OUTPUT_MIME = "image/jpeg";

    private record Size(ImageVariant variant, int width) {
    }

    private static final List<Size> SIZES = List.of(
            new Size(ImageVariant.THUMBNAIL, 320),
            new Size(ImageVariant.MEDIUM, 768),
            new Size(ImageVariant.LARGE, 1600));

    /**
     * Upper bound on the <em>declared</em> raster (width × height) accepted for decoding. The upstream
     * byte-size cap bounds the file, not the decoded image: a tiny, highly compressed source can declare a
     * multi-gigabyte raster and exhaust the heap ("decompression bomb"). 40 MP sits comfortably above any
     * real camera upload while keeping the worst-case decode around ~160MB.
     */
    private static final long MAX_PIXELS = 40_000_000L;

    @Override
    public List<RenderedImage> renditions(byte[] source) {
        requireSaneDimensions(source);
        // Decode the source once, then resize from the in-memory image for each size — rather than
        // re-decoding the raw bytes per rendition (3 decodes of a potentially large image).
        BufferedImage decoded;
        try {
            decoded = ImageIO.read(new ByteArrayInputStream(source));
        } catch (IOException e) {
            throw new UncheckedIOException("media: failed to decode source image", e);
        }
        if (decoded == null) {
            throw new IllegalArgumentException("media: unsupported or corrupt image source");
        }
        List<RenderedImage> out = new ArrayList<>(SIZES.size());
        for (Size size : SIZES) {
            ByteArrayOutputStream buffer = new ByteArrayOutputStream();
            try {
                Thumbnails.of(decoded)
                        .width(size.width())
                        .outputFormat(OUTPUT_FORMAT)
                        .toOutputStream(buffer);
            } catch (IOException e) {
                throw new UncheckedIOException("media: failed to render " + size.variant() + " rendition", e);
            }
            out.add(new RenderedImage(size.variant(), buffer.toByteArray(), OUTPUT_MIME));
        }
        return out;
    }

    /**
     * Reject the source before any pixel is decoded if its declared dimensions blow the {@link #MAX_PIXELS}
     * budget. Reads only the image <em>header</em> via {@link ImageReader#getWidth}/{@code getHeight} —
     * cheap and allocation-free — so a decompression bomb is refused without ever touching its raster.
     */
    private static void requireSaneDimensions(byte[] source) {
        try (ImageInputStream input = ImageIO.createImageInputStream(new ByteArrayInputStream(source))) {
            var readers = ImageIO.getImageReaders(input);
            if (!readers.hasNext()) {
                throw new IllegalArgumentException("media: unsupported or corrupt image source");
            }
            ImageReader reader = readers.next();
            try {
                reader.setInput(input, true, true);
                long width = reader.getWidth(0);
                long height = reader.getHeight(0);
                if (width <= 0 || height <= 0 || width * height > MAX_PIXELS) {
                    throw new IllegalArgumentException("media: declared image size " + width + "x" + height
                            + " exceeds the " + MAX_PIXELS + "-pixel decode budget");
                }
            } finally {
                reader.dispose();
            }
        } catch (IOException e) {
            throw new UncheckedIOException("media: failed to read image header", e);
        }
    }
}