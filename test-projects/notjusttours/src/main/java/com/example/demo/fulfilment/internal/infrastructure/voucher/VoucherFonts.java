package com.example.demo.fulfilment.internal.infrastructure.voucher;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;

/**
 * The typefaces the voucher is drawn with, read from the classpath exactly once.
 *
 * <p><strong>Inter, and only Inter.</strong> The storefront pairs Plus Jakarta Sans for display with Inter for
 * body, and the obvious move is to mirror that here — do not. Plus Jakarta Sans ships no Cyrillic, so every
 * Russian and Ukrainian heading would render as {@code .notdef} boxes while the English and German previews looked
 * perfect. The display/body contrast a second family would give is carried by weight instead. Inter's coverage was
 * checked against all twelve languages, including Ukrainian's Ґ/Є/Ї and Romanian's comma-below ș/ț — the pair that
 * Latin-1 fonts silently substitute with cedilla forms.
 *
 * <p><strong>Static instances, never the variable font.</strong> {@code InterVariable.ttf} would embed as its
 * default master and render every weight at 400 — "bold isn't working", with no error anywhere to explain it.
 *
 * <p>The bytes are held as arrays rather than reopened per render because the PDF builder asks its font supplier
 * once per document, and re-reading ~800 KB from the classpath on every request is pure waste. Each caller gets a
 * fresh {@link ByteArrayInputStream} over the shared array; the arrays themselves are never handed out.
 */
final class VoucherFonts {

    /** The registered family name, used in the stylesheet. Must match what the TTF reports. */
    static final String FAMILY = "Inter";

    private static final String REGULAR_PATH = "/fonts/inter/Inter-Regular.ttf";
    private static final String BOLD_PATH = "/fonts/inter/Inter-Bold.ttf";

    private static final byte[] REGULAR = read(REGULAR_PATH);
    private static final byte[] BOLD = read(BOLD_PATH);

    private VoucherFonts() {
    }

    static InputStream regular() {
        return new ByteArrayInputStream(REGULAR);
    }

    static InputStream bold() {
        return new ByteArrayInputStream(BOLD);
    }


    private static byte[] read(String path) {
        try (InputStream in = VoucherFonts.class.getResourceAsStream(path)) {
            if (in == null) {
                throw new IllegalStateException("voucher: missing font resource " + path
                        + " — the PDF would silently fall back to a Latin-1 base font and render Cyrillic as boxes");
            }
            return in.readAllBytes();
        } catch (IOException e) {
            throw new UncheckedIOException("voucher: failed to read font " + path, e);
        }
    }
}
