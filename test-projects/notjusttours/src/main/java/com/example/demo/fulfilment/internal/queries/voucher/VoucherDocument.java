package com.example.demo.fulfilment.internal.queries.voucher;

import java.util.List;

/**
 * The voucher as flat, finished text — every label translated, every date and amount formatted, every decision
 * already taken.
 *
 * <p>The renderer that consumes this does layout and nothing else: it never sees a {@code Language}, a
 * {@code Translated}, a {@code BigDecimal} or a booking status, and so cannot quietly grow a rule about them.
 * That is what keeps the four booking shapes — excursion with pickup, excursion with a meeting point, round-trip
 * transfer, one-way transfer — from becoming four branches inside a template. They differ only in which
 * {@link Panel}s the mapper produced.
 *
 * @param showPass  whether to print the QR and the entry-pass block. False for a cancelled booking: it still gets
 *                  a document — the record of what was called off and what came back — but nothing scannable.
 *                  The QR itself is not carried here; the renderer derives it from {@link #reference()}, so the
 *                  read side never has to know how a QR is made.
 * @param banner    a warning band across the top, or null. Set when the booking is cancelled.
 */
public record VoucherDocument(
        String reference,
        String heading,
        String statusLabel,
        boolean showPass,
        String banner,
        String whenWhere,
        String partyLine,
        Titles titles,
        List<Line> facts,
        List<Panel> panels,
        List<Group> travellers,
        List<Line> payment,
        String cancellationNote,
        Company company,
        String generatedOn) {

    /**
     * The section headings, translated. Kept together rather than as loose components so the document's shape
     * stays readable, and so the builder reads {@code titles.payment()} instead of taking a bare string on trust.
     */
    public record Titles(String facts, String travellers, String payment, String help, String helpNote,
            String passInstruction) {
    }

    /** A label/value pair, as printed. A null or blank value is rendered as an em dash by the builder. */
    public record Line(String label, String value) {
    }

    /**
     * One bordered block of the body — the hotel pickup, the meeting point, or a single ride leg.
     *
     * @param status    a small pill beside the title (a ride's own status, or "Confirmed" on an announced
     *                  pickup), or null
     * @param highlight draw it on the confirmed tint rather than the neutral one
     * @param notes     free-standing sentences under the lines, such as "we confirm the time the day before"
     */
    public record Panel(String title, String status, boolean highlight, List<Line> lines, List<String> notes) {
    }

    /** A titled set of answers — the booking contact, or one traveller. */
    public record Group(String title, List<Line> lines) {
    }

    /**
     * The issuing company. The header band's lockup is not carried here: it is a brand asset the renderer ships
     * (the white lockup for the navy band), not data about the company — the trading name is its alt text.
     *
     * @param imprint   the statutory lines, already assembled and already filtered: when the registration is
     *                  still {@code content}'s shipped placeholder the registration lines are simply absent
     */
    public record Company(String tradingName, List<String> imprint, List<Line> contact) {
    }
}
