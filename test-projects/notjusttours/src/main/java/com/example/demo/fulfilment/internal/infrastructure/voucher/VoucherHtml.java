package com.example.demo.fulfilment.internal.infrastructure.voucher;

import com.example.demo.fulfilment.internal.queries.voucher.VoucherDocument;
import java.util.List;

/**
 * Builds the voucher's markup from a finished {@link VoucherDocument}.
 *
 * <p>Java rather than a template language, following {@code email}'s {@code HtmlLayout} — and for one extra
 * reason that matters here: template files live outside the Java package tree, so {@code ModularityTests} cannot
 * see them. A template importing another module's internal type would compile and pass the module gate.
 *
 * <p><strong>The renderer parses XML, not HTML.</strong> Three consequences, and all three are silent failures if
 * ignored: every element must be closed ({@code <br/>}, {@code <img …/>}), every attribute quoted, and there are
 * no named entities — {@code &nbsp;} is undefined in XML and throws, so {@code &#160;} is used. No DOCTYPE is
 * emitted either, since an XHTML one sends the parser looking for a DTD.
 *
 * <p>{@link #xml(String)} is the single escape point and the entire injection surface of this feature. Every
 * interpolated value — a customer's answer, a hotel name, a passport number, a frozen place name — passes through
 * it. Nothing bypasses it.
 */
final class VoucherHtml {

    /** Printed where a value is missing, so a row never collapses to an unexplained blank. */
    private static final String EMPTY = "—";

    private VoucherHtml() {
    }

    static String build(VoucherDocument doc) {
        StringBuilder out = new StringBuilder(8192);
        out.append("<html><head><meta charset=\"UTF-8\"/><title>")
                .append(xml(doc.reference()))
                .append("</title><style>")
                .append(VoucherStyles.CSS)
                .append("</style></head><body>");

        imprint(out, doc);
        band(out, doc);
        banner(out, doc);
        pass(out, doc);
        facts(out, doc);
        panels(out, doc);
        travellers(out, doc);
        payment(out, doc);
        help(out, doc);

        out.append("</body></html>");
        return out.toString();
    }

    /** The running footer. Declared once, lifted into every page's bottom margin by the stylesheet. */
    private static void imprint(StringBuilder out, VoucherDocument doc) {
        out.append("<div id=\"imprint\">");
        List<String> lines = doc.company().imprint();
        for (int i = 0; i < lines.size(); i++) {
            if (i > 0) {
                out.append("<br/>");
            }
            out.append(xml(lines.get(i)));
        }
        out.append("</div>");
    }

    private static void band(StringBuilder out, VoucherDocument doc) {
        out.append("<table class=\"band\" width=\"100%\"><tr><td class=\"brand\">");
        // The white lockup the renderer ships (VoucherAssetStreams) — the band is navy, so the colour logo the
        // admin uploads for white paper is the wrong asset here. The trading name rides as the alt text.
        out.append("<img src=\"njt:logo\" alt=\"").append(xml(doc.company().tradingName())).append("\"/>");
        out.append("</td><td align=\"right\">")
                .append("<div class=\"eyebrow\">").append(xml(doc.statusLabel())).append("</div>")
                .append("<div class=\"ref mono\">").append(xml(doc.reference())).append("</div>");
        if (notBlank(doc.whenWhere())) {
            out.append("<div class=\"when\">").append(xml(doc.whenWhere())).append("</div>");
        }
        out.append("</td></tr></table>");
    }

    private static void banner(StringBuilder out, VoucherDocument doc) {
        if (notBlank(doc.banner())) {
            out.append("<div class=\"banner\">").append(xml(doc.banner())).append("</div>");
        }
    }

    private static void pass(StringBuilder out, VoucherDocument doc) {
        out.append("<table class=\"pass\" width=\"100%\"><tr>");
        if (doc.showPass()) {
            out.append("<td class=\"qr\"><img src=\"njt:qr\" alt=\"\"/></td>");
        }
        out.append("<td>")
                .append("<h1>").append(xml(doc.heading())).append("</h1>");
        if (notBlank(doc.whenWhere())) {
            out.append("<div><strong>").append(xml(doc.whenWhere())).append("</strong></div>");
        }
        if (notBlank(doc.partyLine())) {
            out.append("<div class=\"muted\">").append(xml(doc.partyLine())).append("</div>");
        }
        if (doc.showPass()) {
            out.append("<div class=\"instruct\">").append(xml(doc.titles().passInstruction())).append("</div>");
        }
        out.append("</td></tr></table>");
    }

    private static void facts(StringBuilder out, VoucherDocument doc) {
        if (doc.facts().isEmpty()) {
            return;
        }
        out.append("<h2>").append(xml(doc.titles().facts())).append("</h2>");
        lineTable(out, doc.facts(), "facts");
    }

    private static void panels(StringBuilder out, VoucherDocument doc) {
        grid(out, doc.panels(), VoucherHtml::panel);
    }

    private static void panel(StringBuilder out, VoucherDocument.Panel panel) {
        out.append("<div class=\"panel").append(panel.highlight() ? " on" : "").append("\">")
                .append("<h3>").append(xml(panel.title()));
        if (notBlank(panel.status())) {
            out.append(" <span class=\"pill\">").append(xml(panel.status())).append("</span>");
        }
        out.append("</h3>");
        lineTable(out, panel.lines(), "facts");
        for (String note : panel.notes()) {
            out.append("<div class=\"note\">").append(xml(note)).append("</div>");
        }
        out.append("</div>");
    }

    private static void travellers(StringBuilder out, VoucherDocument doc) {
        if (doc.travellers().isEmpty()) {
            return;
        }
        out.append("<h2>").append(xml(doc.titles().travellers())).append("</h2>");
        grid(out, doc.travellers(), VoucherHtml::group);
    }

    private static void group(StringBuilder out, VoucherDocument.Group group) {
        out.append("<div class=\"group\"><div class=\"who\">").append(xml(group.title())).append("</div>");
        lineTable(out, group.lines(), "facts");
        out.append("</div>");
    }

    /**
     * Lays {@code items} out two per row.
     *
     * <p>This is what keeps the ticket on one page: two ride legs, or a booking contact plus two travellers,
     * stacked full width is most of an A4 by itself. An odd item at the end spans both columns instead of
     * sitting in a half-width box with dead space beside it — a lone pickup panel reads as a section, not as a
     * column that lost its pair.
     */
    private static <T> void grid(StringBuilder out, List<T> items, Cell<T> cell) {
        if (items.isEmpty()) {
            return;
        }
        out.append("<table class=\"grid\" width=\"100%\">");
        for (int i = 0; i < items.size(); i += 2) {
            boolean paired = i + 1 < items.size();
            out.append("<tr>");
            out.append(paired ? "<td>" : "<td colspan=\"2\" class=\"wide\">");
            cell.render(out, items.get(i));
            out.append("</td>");
            if (paired) {
                out.append("<td class=\"r\">");
                cell.render(out, items.get(i + 1));
                out.append("</td>");
            }
            out.append("</tr>");
        }
        out.append("</table>");
    }

    /** Renders one grid cell's contents. */
    @FunctionalInterface
    private interface Cell<T> {
        void render(StringBuilder out, T item);
    }

    private static void payment(StringBuilder out, VoucherDocument doc) {
        if (doc.payment().isEmpty() && !notBlank(doc.cancellationNote())) {
            return;
        }
        out.append("<h2>").append(xml(doc.titles().payment())).append("</h2>");
        lineTable(out, doc.payment(), "facts money");
        if (notBlank(doc.cancellationNote())) {
            out.append("<div class=\"terms\">").append(xml(doc.cancellationNote())).append("</div>");
        }
    }

    private static void help(StringBuilder out, VoucherDocument doc) {
        out.append("<div class=\"help\"><strong>").append(xml(doc.titles().help())).append("</strong> ");
        List<VoucherDocument.Line> contact = doc.company().contact();
        for (int i = 0; i < contact.size(); i++) {
            if (i > 0) {
                out.append(" &#160;·&#160; ");
            }
            // A labelled row is the emergency line; it is set apart so it does not read as one more address to
            // write to. Unlabelled rows are ordinary contact details and print bare.
            if (notBlank(contact.get(i).label())) {
                out.append("<strong>").append(xml(contact.get(i).label())).append(":</strong> ");
            }
            out.append(xml(contact.get(i).value()));
        }
        out.append("<br/>").append(xml(doc.titles().helpNote()))
                .append(" <span class=\"muted\">").append(xml(doc.generatedOn())).append("</span></div>");
    }

    private static void lineTable(StringBuilder out, List<VoucherDocument.Line> lines, String cssClass) {
        if (lines.isEmpty()) {
            return;
        }
        out.append("<table class=\"").append(cssClass).append("\" width=\"100%\">");
        for (VoucherDocument.Line line : lines) {
            out.append("<tr><td class=\"k\">").append(xml(line.label()))
                    .append("</td><td class=\"v\">")
                    .append(notBlank(line.value()) ? xml(line.value()) : EMPTY)
                    .append("</td></tr>");
        }
        out.append("</table>");
    }

    private static boolean notBlank(String value) {
        return value != null && !value.isBlank();
    }

    /**
     * The single escape point. Handles the five XML predefined entities and drops characters XML 1.0 forbids
     * outright — a stray control byte in a customer's pasted answer would otherwise abort the whole parse, and a
     * booking would become undownloadable for a reason no log would explain.
     */
    static String xml(String value) {
        if (value == null) {
            return "";
        }
        StringBuilder out = new StringBuilder(value.length() + 16);
        for (int i = 0; i < value.length(); i++) {
            char c = value.charAt(i);
            switch (c) {
                case '&' -> out.append("&amp;");
                case '<' -> out.append("&lt;");
                case '>' -> out.append("&gt;");
                case '"' -> out.append("&quot;");
                case '\'' -> out.append("&apos;");
                default -> {
                    boolean legal = c == '\t' || c == '\n' || c == '\r' || (c >= 0x20 && c <= 0xD7FF)
                            || (c >= 0xE000 && c <= 0xFFFD);
                    if (legal) {
                        out.append(c);
                    }
                }
            }
        }
        return out.toString();
    }
}
