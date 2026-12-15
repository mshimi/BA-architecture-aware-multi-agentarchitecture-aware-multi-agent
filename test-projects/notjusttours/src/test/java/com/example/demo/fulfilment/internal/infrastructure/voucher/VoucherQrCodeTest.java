package com.example.demo.fulfilment.internal.infrastructure.voucher;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.google.zxing.BinaryBitmap;
import com.google.zxing.DecodeHintType;
import com.google.zxing.Result;
import com.google.zxing.client.j2se.BufferedImageLuminanceSource;
import com.google.zxing.common.HybridBinarizer;
import com.google.zxing.qrcode.QRCodeReader;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.util.EnumMap;
import java.util.Map;
import javax.imageio.ImageIO;
import org.assertj.core.data.Offset;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

/**
 * The parity contract with the storefront's entry pass.
 *
 * <p>These assertions are deliberately about what a scanner sees, not about pixels. ZXing and {@code qrcode.react}
 * choose their data mask independently, so the two images can differ while both being correct; a pixel comparison
 * would fail for a reason nobody should have to care about.
 */
class VoucherQrCodeTest {

    private static final int WHITE = 0xFFFFFF;
    private static final int INK = 0x071C29;

    @ParameterizedTest
    @ValueSource(strings = {"BKG-4F2A81", "BKG-000001", "BKG-ZZZZZZ"})
    @DisplayName("decodes back to the bare booking reference — the payload, with the badge painted over it")
    void decodesToTheReference(String reference) throws Exception {
        BufferedImage image = render(reference);

        assertThat(decode(image))
                .as("the QR must carry the reference verbatim: no URL, no token, nothing the web does not encode")
                .isEqualTo(reference);
    }

    @Test
    @DisplayName("keeps a two-module quiet zone, matching the web's marginSize={2}")
    void keepsATwoModuleQuietZone() throws Exception {
        BufferedImage image = render("BKG-4F2A81");

        int border = whiteBorderPx(image);
        int scale = moduleScale(image, border);

        assertThat(border)
                .as("quiet zone should be exactly 2 modules; ZXing's own default of 4 would show up here")
                .isEqualTo(2 * scale);
    }

    @Test
    @DisplayName("paints the NJT badge at the web's 52/236 of the symbol, centred")
    void paintsTheBadgeAtTheWebsRatio() throws Exception {
        BufferedImage image = render("BKG-4F2A81");
        int side = image.getWidth();
        int centre = side / 2;

        double badge = side * 52.0 / 236.0;
        double origin = (side - badge) / 2.0;   // x0 and y0 are equal — the badge is square and centred
        double u = badge / 100.0;               // one viewBox unit

        // Measured on the row at 33 viewBox units: below the plate's rounded top corners (which span 11u–30u) and
        // above the white NJT glyphs (roughly 40u–62u). The obvious choice — the plate's own centre row — runs
        // straight through the letters, so the dark run there is only the gap between two strokes.
        int row = (int) Math.round(origin + 33 * u);

        int left = centre;
        while (left > 0 && !isWhite(image.getRGB(left - 1, row))) {
            left--;
        }
        int right = centre;
        while (right < side - 1 && !isWhite(image.getRGB(right + 1, row))) {
            right++;
        }

        int expectedInner = (int) Math.round(badge * 78 / 100.0);

        assertThat(right - left + 1)
                .as("inner plate is 78/100 of a badge that is 52/236 of the symbol")
                .isCloseTo(expectedInner, Offset.offset(4));
        assertThat((left + right) / 2)
                .as("the badge must sit on the symbol's centre")
                .isCloseTo(centre, Offset.offset(3));
    }

    @Test
    @DisplayName("uses brand-900 ink on white, the same two colours as the web")
    void usesTheWebsColours() throws Exception {
        BufferedImage image = render("BKG-4F2A81");

        assertThat(image.getRGB(0, 0) & 0xFFFFFF)
                .as("the quiet zone is the background colour")
                .isEqualTo(WHITE);

        boolean hasInk = false;
        for (int y = 0; y < image.getHeight() && !hasInk; y++) {
            for (int x = 0; x < image.getWidth(); x++) {
                if ((image.getRGB(x, y) & 0xFFFFFF) == INK) {
                    hasInk = true;
                    break;
                }
            }
        }
        assertThat(hasInk).as("modules are drawn in brand-900 (#071c29), not pure black").isTrue();
    }

    @Test
    @DisplayName("refuses to render without a reference — the payload is the whole point")
    void refusesAnEmptyReference() {
        assertThatThrownBy(() -> VoucherQrCode.png("  "))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("payload");
    }

    // --- helpers ---------------------------------------------------------------------------------------------

    private static BufferedImage render(String reference) throws IOException {
        byte[] png = VoucherQrCode.png(reference);
        assertThat(png).isNotEmpty();
        return ImageIO.read(new ByteArrayInputStream(png));
    }

    private static String decode(BufferedImage image) throws Exception {
        Map<DecodeHintType, Object> hints = new EnumMap<>(DecodeHintType.class);
        hints.put(DecodeHintType.TRY_HARDER, Boolean.TRUE);
        BinaryBitmap bitmap = new BinaryBitmap(new HybridBinarizer(new BufferedImageLuminanceSource(image)));
        Result result = new QRCodeReader().decode(bitmap, hints);
        return result.getText();
    }

    /** Width in pixels of the all-white border, measured along the top-left diagonal. */
    private static int whiteBorderPx(BufferedImage image) {
        int n = 0;
        while (n < image.getWidth() && isWhite(image.getRGB(n, n))) {
            n++;
        }
        return n;
    }

    /**
     * The pixel size of one module, read off the finder pattern: the first dark run on the row just inside the
     * quiet zone is the finder's 7-module bar, so the run divided by seven is the scale.
     */
    private static int moduleScale(BufferedImage image, int border) {
        int row = border + 1;
        int run = 0;
        int x = border;
        while (x < image.getWidth() && !isWhite(image.getRGB(x, row))) {
            run++;
            x++;
        }
        return run / 7;
    }

    private static boolean isWhite(int rgb) {
        return (rgb & 0xFFFFFF) == WHITE;
    }
}
