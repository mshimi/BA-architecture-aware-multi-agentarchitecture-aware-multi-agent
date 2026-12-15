package com.example.demo.media.internal.infrastructure;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatIllegalArgumentException;

import com.example.demo.media.ImageVariant;
import com.example.demo.media.internal.domain.ImageProcessor;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.ByteBuffer;
import java.util.zip.CRC32;
import javax.imageio.ImageIO;
import org.junit.jupiter.api.Test;

/**
 * The processor renders the three responsive renditions from a real image, refuses garbage bytes, and —
 * the decompression-bomb guard — refuses an image whose <em>declared</em> dimensions blow the pixel budget
 * before a single pixel is decoded (a 100KB PNG declaring 50,000×50,000 px would otherwise allocate a
 * multi-gigabyte raster).
 */
class ThumbnailatorImageProcessorTest {

    private final ThumbnailatorImageProcessor processor = new ThumbnailatorImageProcessor();

    private static byte[] pngOf(int width, int height) {
        BufferedImage image = new BufferedImage(width, height, BufferedImage.TYPE_INT_RGB);
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        try {
            ImageIO.write(image, "png", out);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
        return out.toByteArray();
    }

    /**
     * A real PNG whose IHDR header is patched to declare {@code declaredWidth × declaredHeight}. Only the
     * header lies — exactly like a crafted bomb — so the guard must reject it from the header alone.
     * (IHDR layout: bytes 16-19 width, 20-23 height; its CRC at 29-32 covers bytes 12-28.)
     */
    private static byte[] pngDeclaring(long declaredWidth, long declaredHeight) {
        byte[] png = pngOf(4, 4);
        ByteBuffer.wrap(png).putInt(16, (int) declaredWidth).putInt(20, (int) declaredHeight);
        CRC32 crc = new CRC32();
        crc.update(png, 12, 17); // "IHDR" + the 13 data bytes
        ByteBuffer.wrap(png).putInt(29, (int) crc.getValue());
        return png;
    }

    @Test
    void rendersTheThreeResponsiveRenditionsAsJpeg() {
        var renditions = processor.renditions(pngOf(64, 32));

        assertThat(renditions).hasSize(3);
        assertThat(renditions).extracting(ImageProcessor.RenderedImage::variant)
                .containsExactly(ImageVariant.THUMBNAIL, ImageVariant.MEDIUM, ImageVariant.LARGE);
        assertThat(renditions).allSatisfy(rendered -> {
            assertThat(rendered.data()).isNotEmpty();
            assertThat(rendered.mimeType()).isEqualTo("image/jpeg");
        });
    }

    @Test
    void refusesADecompressionBombFromTheHeaderAlone() {
        byte[] bomb = pngDeclaring(50_000, 50_000); // 2.5 gigapixels declared in a few hundred bytes

        assertThatIllegalArgumentException()
                .isThrownBy(() -> processor.renditions(bomb))
                .withMessageContaining("decode budget");
    }

    @Test
    void acceptsAnImageInsideThePixelBudget() {
        // 3000×3000 = 9 MP — a plausible camera photo, well inside the 40 MP budget.
        byte[] large = pngDeclaring(3_000, 3_000);

        // The header passes the guard; the full decode then fails on the mismatched pixel data (our test
        // file only carries 4×4 of it), surfacing as an I/O error — which proves the guard did not reject
        // it. A real photo of this size decodes normally.
        org.assertj.core.api.Assertions.assertThatExceptionOfType(UncheckedIOException.class)
                .isThrownBy(() -> processor.renditions(large));
    }

    @Test
    void refusesBytesThatAreNotAnImage() {
        assertThatIllegalArgumentException()
                .isThrownBy(() -> processor.renditions("not an image".getBytes()))
                .withMessageContaining("unsupported or corrupt");
    }
}
