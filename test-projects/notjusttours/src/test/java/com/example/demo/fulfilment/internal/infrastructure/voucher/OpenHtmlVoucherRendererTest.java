package com.example.demo.fulfilment.internal.infrastructure.voucher;

import static org.assertj.core.api.Assertions.assertThat;

import com.example.demo.fulfilment.internal.queries.voucher.VoucherDocument;
import java.io.IOException;
import java.util.List;
import org.apache.pdfbox.Loader;
import org.apache.pdfbox.cos.COSName;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.pdmodel.PDPage;
import org.apache.pdfbox.pdmodel.PDResources;
import org.apache.pdfbox.pdmodel.graphics.image.PDImageXObject;
import org.apache.pdfbox.pdmodel.font.PDFont;
import org.apache.pdfbox.pdmodel.font.PDType0Font;
import org.apache.pdfbox.text.PDFTextStripper;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * The font-coverage gate.
 *
 * <p>The whole reason this feature carries risk is that a PDF renders happily with missing glyphs: the layout is
 * right, the English preview is perfect, and every Russian voucher is a page of empty boxes. Extracting the text
 * back out is the proof it did not happen — a {@code .notdef} extracts as nothing or as a question mark, never as
 * the letter it was meant to be.
 */
class OpenHtmlVoucherRendererTest {

    private final OpenHtmlVoucherRenderer renderer = new OpenHtmlVoucherRenderer();

    @Test
    @DisplayName("renders Cyrillic and Romanian comma-below as real letters, not .notdef boxes")
    void rendersEveryScript() throws Exception {
        String russian = "Бронирование Ваучер Место встречи";
        String romanian = "Punct de întâlnire · șofer · țară";
        String hungarian = "Hőség tűz — kirándulás";

        byte[] pdf = renderer.render(document(russian, romanian, hungarian));
        String text = extractText(pdf);

        assertThat(text)
                .as("Cyrillic must survive the round trip — boxes would extract as nothing")
                .contains("Бронирование", "Ваучер", "Место встречи");
        assertThat(text)
                .as("Romanian comma-below ș/ț is the pair Latin-1 fonts silently swap for cedillas")
                .contains("întâlnire", "șofer", "țară");
        assertThat(text).contains("Hőség", "tűz");
    }

    @Test
    @DisplayName("embeds and subsets every font it uses")
    void embedsAndSubsetsFonts() throws Exception {
        byte[] pdf = renderer.render(document("Бронирование", "șofer", "tűz"));

        try (PDDocument doc = Loader.loadPDF(pdf)) {
            boolean sawOne = false;
            for (PDPage page : doc.getPages()) {
                for (var name : page.getResources().getFontNames()) {
                    PDFont font = page.getResources().getFont(name);
                    sawOne = true;
                    assertThat(font).isInstanceOf(PDType0Font.class);
                    assertThat(font.getFontDescriptor().getFontFile2())
                            .as("%s must be embedded — a non-embedded font cannot carry Cyrillic", font.getName())
                            .isNotNull();
                    assertThat(font.getName())
                            .as("%s should be subsetted (a six-letter tag then '+')", font.getName())
                            .matches("^[A-Z]{6}\\+.*");
                }
            }
            assertThat(sawOne).as("the document should use at least one font").isTrue();
        }
    }

    @Test
    @DisplayName("a confirmed booking fits one page and stays small")
    void staysOnePageAndSmall() throws Exception {
        byte[] pdf = renderer.render(document("Sunset Desert Safari", "Hurghada", "Sunrise Resort"));

        try (PDDocument doc = Loader.loadPDF(pdf)) {
            assertThat(doc.getNumberOfPages())
                    .as("the lean ticket is designed to fit one A4")
                    .isEqualTo(1);
        }
        assertThat(pdf.length)
                .as("a size blow-up means font subsetting stopped working")
                .isLessThan(400_000);
    }

    @Test
    @DisplayName("the header band carries the bundled white lockup, whatever the company uploaded elsewhere")
    void bandCarriesTheBundledLockup() throws Exception {
        byte[] pdf = renderer.render(document("Sunset Desert Safari", "Hurghada", "Steigenberger Al Dau"));

        List<int[]> images = imageSizes(pdf);
        assertThat(images).as("the lockup (804×150) and the QR — nothing else")
                .anySatisfy(size -> assertThat(size).containsExactly(804, 150))
                .anySatisfy(size -> assertThat(size[0]).isEqualTo(size[1]))
                .hasSize(2);
    }

    @Test
    @DisplayName("a cancelled booking carries no QR image at all — only the lockup")
    void cancelledCarriesNoQr() throws Exception {
        VoucherDocument cancelled = new VoucherDocument(
                "BKG-4F2A81", "Sunset Desert Safari", "Cancelled",
                false, "This booking was cancelled",
                "12 March 2026", "2 adults",
                titles(), List.of(), List.of(), List.of(),
                List.of(new VoucherDocument.Line("Paid", "EUR 240.00")),
                "240.00 was credited to your balance.",
                company(), "Generated 12 March 2026");

        byte[] pdf = renderer.render(cancelled);

        assertThat(imageSizes(pdf))
                .as("nothing scannable may exist on a cancelled booking's document — the lockup is the only image")
                .singleElement()
                .satisfies(size -> assertThat(size).containsExactly(804, 150));
        assertThat(extractText(pdf)).contains("This booking was cancelled");
    }

    @Test
    @DisplayName("escapes markup in customer-supplied values instead of breaking the parse")
    void escapesCustomerValues() throws Exception {
        String hostile = "O'Brien & <script>alert(1)</script>";
        VoucherDocument doc = new VoucherDocument(
                "BKG-4F2A81", hostile, "Confirmed", true, null,
                "12 March 2026", "2 adults", titles(), List.of(), List.of(),
                List.of(new VoucherDocument.Group("Booking contact",
                        List.of(new VoucherDocument.Line("Name", hostile)))),
                List.of(), null, company(), "Generated 12 March 2026");

        String text = extractText(renderer.render(doc));

        assertThat(text).contains("O'Brien & <script>");
    }

    // --- fixtures --------------------------------------------------------------------------------------------

    private static VoucherDocument document(String heading, String place, String hotel) {
        return new VoucherDocument(
                "BKG-4F2A81",
                heading,
                "Confirmed",
                true,
                null,
                "12 March 2026 · 14:30",
                "2 adults · 1 child",
                titles(),
                List.of(new VoucherDocument.Line("Duration", "~6 h"),
                        new VoucherDocument.Line("Travellers", "2 adults · 1 child"),
                        new VoucherDocument.Line("Tour type", "Shared tour")),
                // Two panels and three traveller groups — the realistic worst case for a lean ticket. A thinner
                // fixture would fit one page whatever the layout did, and would not notice a regression.
                List.of(new VoucherDocument.Panel("Hotel pickup", "Confirmed", true,
                                List.of(new VoucherDocument.Line("Time", "13:45"),
                                        new VoucherDocument.Line("Place", hotel)),
                                List.of("Included in your total: EUR 20.00")),
                        new VoucherDocument.Panel("Meeting point", null, false,
                                List.of(new VoucherDocument.Line("Where", place),
                                        new VoucherDocument.Line("Address", "Marina Boulevard, Hurghada 84511")),
                                List.of())),
                List.of(new VoucherDocument.Group("Booking contact",
                                List.of(new VoucherDocument.Line("Name", place),
                                        new VoucherDocument.Line("Email", "guest@example.com"),
                                        new VoucherDocument.Line("Phone", "+49 170 0000000"))),
                        new VoucherDocument.Group("Lead traveller",
                                List.of(new VoucherDocument.Line("Name", place),
                                        new VoucherDocument.Line("Passport", "X1234567"),
                                        new VoucherDocument.Line("Nationality", "Germany"))),
                        new VoucherDocument.Group("Child 1 · age 7",
                                List.of(new VoucherDocument.Line("Name", hotel),
                                        new VoucherDocument.Line("Passport", "X1234568")))),
                List.of(new VoucherDocument.Line("Paid", "EUR 240.00"),
                        new VoucherDocument.Line("Paid on", "4 March 2026")),
                "Free cancellation until 10 March 2026",
                company(),
                "Generated 12 March 2026");
    }

    private static VoucherDocument.Titles titles() {
        return new VoucherDocument.Titles("When & where", "Traveller details", "Payment", "Need help?",
                "Please quote your booking reference.", "Show this to your guide or driver");
    }

    private static VoucherDocument.Company company() {
        return new VoucherDocument.Company("not just tours",
                List.of("Not Just Tours GmbH · Bahnhofstraße 1 · 44623 Herne · Germany"),
                List.of(new VoucherDocument.Line("Email", "info@notjusttours.com"),
                        new VoucherDocument.Line("Phone", "+49 000 000000")));
    }

    /** Width × height of every image XObject in the document, in page order. */
    private static List<int[]> imageSizes(byte[] pdf) throws IOException {
        List<int[]> sizes = new java.util.ArrayList<>();
        try (PDDocument doc = Loader.loadPDF(pdf)) {
            for (PDPage page : doc.getPages()) {
                PDResources resources = page.getResources();
                for (COSName name : resources.getXObjectNames()) {
                    if (resources.getXObject(name) instanceof PDImageXObject image) {
                        sizes.add(new int[] {image.getWidth(), image.getHeight()});
                    }
                }
            }
        }
        return sizes;
    }

    private static String extractText(byte[] pdf) throws IOException {
        try (PDDocument doc = Loader.loadPDF(pdf)) {
            return new PDFTextStripper().getText(doc);
        }
    }
}
