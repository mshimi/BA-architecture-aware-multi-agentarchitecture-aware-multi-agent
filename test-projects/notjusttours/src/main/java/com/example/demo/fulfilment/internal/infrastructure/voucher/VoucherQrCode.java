package com.example.demo.fulfilment.internal.infrastructure.voucher;

import com.google.zxing.EncodeHintType;
import com.google.zxing.WriterException;
import com.google.zxing.qrcode.decoder.ErrorCorrectionLevel;
import com.google.zxing.qrcode.encoder.ByteMatrix;
import com.google.zxing.qrcode.encoder.Encoder;
import com.google.zxing.qrcode.encoder.QRCode;
import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.util.EnumMap;
import java.util.Map;
import javax.imageio.ImageIO;

/**
 * The voucher's QR code, drawn to match the storefront's entry pass.
 *
 * <p>The web renders it with {@code qrcode.react}; this renders it with ZXing. They will not produce
 * byte-identical images — both pick the data mask by penalty score and their tie-breaks may differ — and that is
 * fine. What must match is everything a scanner or a person can observe: the <strong>payload</strong> (the bare
 * booking reference, no URL and no token), the <strong>error-correction level</strong> (H), the
 * <strong>quiet zone</strong> (2 modules) and the <strong>centre badge</strong>. The test asserts the payload
 * decodes, never that the pixels match.
 *
 * <p><strong>Why not {@code QRCodeWriter}.</strong> The obvious entry point takes a target pixel size and honours
 * it as a canvas: it scales by integer division and centre-pads whatever is left over as extra quiet zone. The
 * margin would then differ from the web's by an unpredictable amount. Going one level down to {@link Encoder}
 * yields the raw module matrix with no quiet zone at all, so the 2-module border is added here, exactly.
 *
 * <p><strong>The badge is baked into the raster</strong> rather than layered over it in CSS. It makes the QR one
 * self-contained artefact a test can lock, and avoids betting the entry pass on the PDF engine's rounded-corner
 * support. The web sets {@code excavate: true}, which clears the modules underneath; painting an opaque plate over
 * them is visually identical, and at level H — 30% recovery, against a badge covering under 5% of the symbol —
 * losing them costs nothing.
 */
final class VoucherQrCode {

    /** Modules of quiet zone. Mirrors the web's {@code marginSize={2}}; ZXing's own default would be 4. */
    private static final int MARGIN_MODULES = 2;

    /** Target edge in pixels, sized so a ~38 mm print box lands near 320 DPI. */
    private static final int TARGET_PX = 480;

    /** Floor on the module size, so a longer reference still scales by whole pixels rather than being resampled. */
    private static final int MIN_SCALE = 8;

    /** The web's badge-to-symbol ratio: a 52 px mark on a 236 px code. */
    private static final double BADGE_RATIO = 52.0 / 236.0;

    private static final Color INK = new Color(0x07, 0x1C, 0x29);   // brand-900, the web's fgColor
    private static final Color PAPER = Color.WHITE;

    private static final String BADGE_PATH = "/voucher/njt-badge.png";
    private static final BufferedImage BADGE = loadBadge();

    private VoucherQrCode() {
    }

    /**
     * Read once at class load. A missing asset fails here rather than on a customer's first download — the same
     * bargain the fonts make, and for the same reason: this is a packaging mistake, not a runtime condition.
     */
    private static BufferedImage loadBadge() {
        try (java.io.InputStream in = VoucherQrCode.class.getResourceAsStream(BADGE_PATH)) {
            if (in == null) {
                throw new IllegalStateException("voucher QR: missing badge asset " + BADGE_PATH);
            }
            return ImageIO.read(in);
        } catch (IOException e) {
            throw new UncheckedIOException("voucher QR: failed to read " + BADGE_PATH, e);
        }
    }

    /**
     * A PNG of the QR for {@code reference}, badge included.
     *
     * @param reference the booking reference, encoded verbatim — this is the whole payload
     */
    static byte[] png(String reference) {
        if (reference == null || reference.isBlank()) {
            throw new IllegalArgumentException("voucher QR: the booking reference is the payload and must be set");
        }
        ByteMatrix modules = encode(reference);
        BufferedImage image = draw(modules);
        return toPng(image);
    }

    /**
     * The raw module matrix — no quiet zone, no scaling. The version is left unset so ZXing picks the smallest
     * that fits, which is what the web component does too; pinning one would only make the two diverge.
     */
    private static ByteMatrix encode(String reference) {
        Map<EncodeHintType, Object> hints = new EnumMap<>(EncodeHintType.class);
        hints.put(EncodeHintType.CHARACTER_SET, "UTF-8");
        try {
            QRCode code = Encoder.encode(reference, ErrorCorrectionLevel.H, hints);
            return code.getMatrix();
        } catch (WriterException e) {
            throw new IllegalStateException("voucher QR: could not encode reference " + reference, e);
        }
    }

    private static BufferedImage draw(ByteMatrix modules) {
        int across = modules.getWidth() + 2 * MARGIN_MODULES;
        int scale = Math.max(MIN_SCALE, ceilDiv(TARGET_PX, across));
        int side = across * scale;

        BufferedImage image = new BufferedImage(side, side, BufferedImage.TYPE_INT_RGB);
        Graphics2D g = image.createGraphics();
        try {
            g.setColor(PAPER);
            g.fillRect(0, 0, side, side);

            // Modules are drawn as whole-pixel rectangles with antialiasing off. A softened QR edge is a scanning
            // failure, not a cosmetic difference.
            g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_OFF);
            g.setColor(INK);
            for (int y = 0; y < modules.getHeight(); y++) {
                for (int x = 0; x < modules.getWidth(); x++) {
                    if (modules.get(x, y) == 1) {
                        g.fillRect((MARGIN_MODULES + x) * scale, (MARGIN_MODULES + y) * scale, scale, scale);
                    }
                }
            }

            drawBadge(g, side);
        } finally {
            g.dispose();
        }
        return image;
    }

    /**
     * The NJT mark, composited over the centre of the symbol from a pre-rendered asset.
     *
     * <p><strong>Baked rather than drawn, because AWT cannot rasterise text here.</strong> The badge used to be
     * built at runtime — two rounded rectangles and "NJT" set in Inter Bold via {@link java.awt.Font#createFont}.
     * That works on a developer machine and fails on the deployed one: the buildpack's JRE ships no native font
     * manager, so {@code createFont} throws and every download 500s. Nothing in the PDF itself depends on AWT —
     * PDFBox parses and embeds TrueType in pure Java — so the QR badge was the only place the runtime needed a
     * font subsystem, and now it needs none. Shapes and image compositing are pure Java and work headless
     * anywhere.
     *
     * <p>The asset is generated from the same geometry the web component uses (a 100-unit viewBox: white plate at
     * 2/96 radius 26, dark plate at 11/78 radius 19, "NJT" centred one unit low) at 512&nbsp;px, so scaling it
     * down to the badge size stays crisp.
     */
    private static void drawBadge(Graphics2D g, int side) {
        int badge = (int) Math.round(side * BADGE_RATIO);
        int origin = (side - badge) / 2;

        g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
        g.setRenderingHint(RenderingHints.KEY_INTERPOLATION,
                RenderingHints.VALUE_INTERPOLATION_BILINEAR);
        g.drawImage(BADGE, origin, origin, badge, badge, null);
    }

    private static byte[] toPng(BufferedImage image) {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        try {
            ImageIO.write(image, "png", out);
        } catch (IOException e) {
            throw new UncheckedIOException("voucher QR: failed to encode the symbol as PNG", e);
        }
        return out.toByteArray();
    }

    private static int ceilDiv(int dividend, int divisor) {
        return -Math.floorDiv(-dividend, divisor);
    }
}
