package com.example.demo.fulfilment.internal.infrastructure.voucher;

import com.example.demo.fulfilment.internal.queries.voucher.VoucherDocument;
import com.example.demo.fulfilment.internal.queries.voucher.VoucherRenderer;
import com.openhtmltopdf.pdfboxout.PdfRendererBuilder;
import com.openhtmltopdf.slf4j.Slf4jLogger;
import com.openhtmltopdf.util.XRLog;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.UncheckedIOException;
import org.springframework.stereotype.Component;

/**
 * The {@link VoucherRenderer} — the only class in the codebase that imports a PDF library.
 *
 * <p>openhtmltopdf on PDFBox: pure Java, no headless browser, no native dependency. That matters on a
 * single-instance deployment with one vCPU, where a Chromium process per render would be the largest thing in
 * the container.
 *
 * <p><strong>Fonts are registered, never assumed.</strong> Only Inter is declared, and the constructor fails
 * fast if its bytes are missing. Left to itself the engine falls back to a PDF base-14 font, which is Latin-1
 * only — the document would render perfectly in English and German and come out as empty boxes in Russian, with
 * nothing logged anywhere. A startup failure is a much better outcome than that.
 *
 * <p>Subsetting is on for both weights. Without it every voucher would carry ~800 KB of font; with it, the ~150
 * distinct glyphs a document actually uses come to a few tens of kilobytes.
 */
@Component
class OpenHtmlVoucherRenderer implements VoucherRenderer {

    /** Weights that must match what the stylesheet asks for. */
    private static final int REGULAR = 400;
    private static final int BOLD = 700;

    OpenHtmlVoucherRenderer() {
        // Route the engine's java.util.logging output into logback, so layout warnings land in the app's log
        // format instead of on stderr.
        XRLog.setLoggerImpl(new Slf4jLogger());

        // Touch both faces now rather than on the first customer download: a missing or unreadable font is a
        // packaging mistake, and it should stop the application, not silently produce unreadable documents.
        VoucherFonts.regular();
        VoucherFonts.bold();

        // And draw one throwaway QR, which forces the badge asset to load and exercises ImageIO end to end.
        // This check exists because the first version of this feature reached production and 500'd on every
        // download: the QR badge rasterised text through AWT, and the deployed JRE has no font manager. That
        // failed on a customer's click, not at boot, and cost a deploy to find. A few milliseconds at startup
        // buys a failure that shows up in the revision's own logs instead.
        VoucherQrCode.png("BKG-STARTUP");
    }

    @Override
    public byte[] render(VoucherDocument document) {
        String html = VoucherHtml.build(document);
        // The QR is made here rather than carried in the document: it is a property of the reference and of how
        // this renderer draws, so the read side has no reason to know ZXing exists.
        byte[] qr = document.showPass() ? VoucherQrCode.png(document.reference()) : null;
        VoucherAssetStreams assets = new VoucherAssetStreams(qr);

        ByteArrayOutputStream out = new ByteArrayOutputStream(64 * 1024);
        PdfRendererBuilder builder = new PdfRendererBuilder();
        builder.useFastMode();
        builder.useFont(VoucherFonts::regular, VoucherFonts.FAMILY, REGULAR,
                PdfRendererBuilder.FontStyle.NORMAL, true);
        builder.useFont(VoucherFonts::bold, VoucherFonts.FAMILY, BOLD,
                PdfRendererBuilder.FontStyle.NORMAL, true);
        builder.useProtocolsStreamImplementation(assets, VoucherAssetStreams.PROTOCOL);
        // The base URL is null on purpose: every asset is resolved through the njt: factory above, so the
        // renderer has no reason to reach the filesystem or the network for anything.
        builder.withHtmlContent(html, null);
        builder.toStream(out);

        try {
            builder.run();
        } catch (IOException e) {
            throw new UncheckedIOException("voucher: failed to render " + document.reference(), e);
        }
        return out.toByteArray();
    }
}
