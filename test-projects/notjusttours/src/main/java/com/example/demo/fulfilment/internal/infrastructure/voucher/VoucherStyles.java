package com.example.demo.fulfilment.internal.infrastructure.voucher;

/**
 * The voucher's stylesheet.
 *
 * <p><strong>CSS 2.1 only.</strong> The renderer is a print engine, not a browser: there is no flexbox and no
 * grid, so anything side-by-side is a table and anything stacked is a block. Trying to reach for modern layout
 * here does not error — it is silently ignored, and the page comes out as one long column, which is the failure
 * mode to watch for.
 *
 * <p>Colours are the storefront's own tokens, so the printed document and the booking page are visibly the same
 * artefact. The one family is Inter at two weights: see {@link VoucherFonts} for why a second display face would
 * break Russian.
 *
 * <p>The footer is a <em>running element</em> — declared once in the body, lifted into every page's bottom margin
 * by {@code position: running()}. The page indicator is deliberately numeric ({@code 1 / 1}) rather than "Page 1
 * of 1": CSS counters cannot be interpolated into a translated sentence, and a numeral reads correctly in all
 * twelve languages without one.
 */
final class VoucherStyles {

    private VoucherStyles() {
    }

    static final String CSS = """
            @page {
              size: A4 portrait;
              margin: 14mm 14mm 20mm 14mm;
              @bottom-left  { content: element(imprint); }
              @bottom-right { content: counter(page) " / " counter(pages); font-family: Inter; font-size: 7pt;
                              color: #a8a29e; }
            }

            body {
              font-family: Inter;
              font-size: 8.5pt;
              line-height: 1.35;
              color: #1c1917;
              margin: 0;
            }

            /* ── header band ─────────────────────────────────────────────────────────────── */
            .band { background-color: #071c29; color: #ffffff; padding: 4.5mm 6mm; }
            .band td { vertical-align: middle; }
            .brand { font-size: 12.5pt; font-weight: 700; letter-spacing: -0.2pt; }
            .brand img { height: 9mm; }
            .band .eyebrow { font-size: 6.5pt; font-weight: 700; letter-spacing: 1.1pt; color: #8fa3ad;
                             text-transform: uppercase; }
            .band .ref { font-family: Inter; font-size: 14pt; font-weight: 700; letter-spacing: 0.6pt; }
            .band .when { font-size: 8pt; color: #c3d0d7; padding-top: 0.6mm; }

            /* ── the cancelled warning band ──────────────────────────────────────────────── */
            .banner { background-color: #fff1ed; color: #c43e22; border: 0.4mm solid #e54e30;
                      padding: 2.5mm 4mm; margin-top: 3mm; font-weight: 700; font-size: 9.5pt; }

            /* ── entry pass ──────────────────────────────────────────────────────────────── */
            .pass { margin-top: 3.5mm; border: 0.3mm solid #ede0c8; }
            .pass td { vertical-align: top; padding: 3.5mm 4mm; }
            .pass .qr { width: 38mm; }
            .pass .qr img { width: 33mm; height: 33mm; }
            .pass h1 { font-size: 12.5pt; font-weight: 700; margin: 0 0 1mm 0; color: #071c29;
                       line-height: 1.18; }
            .pass .instruct { font-size: 7.5pt; color: #78716c; margin-top: 2mm; }

            /* ── sections ────────────────────────────────────────────────────────────────── */
            h2 { font-size: 9.5pt; font-weight: 700; color: #0a2e42; margin: 4mm 0 1.2mm 0; }

            table.facts { width: 100%; border-collapse: collapse; }
            table.facts td { padding: 0.9mm 0; border-bottom: 0.2mm solid #ede0c8; vertical-align: top; }
            table.facts td.k { width: 32mm; color: #57534e; font-size: 7.5pt; }
            table.facts td.v { font-weight: 600; }

            /*
             * Two-up grid for panels and traveller groups. This is what keeps the ticket on one page: three
             * traveller groups or two ride legs stacked full-width is most of an A4 on its own. A lone item, or
             * the odd one at the end, spans both columns rather than sitting in a half-width box.
             */
            table.grid { width: 100%; border-collapse: collapse; }
            table.grid > tbody > tr > td { vertical-align: top; width: 50%; padding: 0 1.6mm 2.4mm 0; }
            table.grid > tbody > tr > td.r { padding: 0 0 2.4mm 1.6mm; }
            table.grid > tbody > tr > td.wide { width: auto; padding: 0 0 2.4mm 0; }

            /* ── panels: pickup, meeting point, one per ride leg ─────────────────────────── */
            .panel { border: 0.3mm solid #ede0c8; background-color: #fdf9f2; padding: 2.8mm 3.5mm; }
            .panel.on { border-color: #3f9a8c; background-color: #edfaf7; }
            .panel h3 { font-size: 9pt; font-weight: 700; color: #0a2e42; margin: 0 0 1.2mm 0; }
            .panel .pill { font-size: 6.5pt; font-weight: 700; letter-spacing: 0.6pt; text-transform: uppercase;
                           color: #2f7a6f; }
            .panel .note { font-size: 7.5pt; color: #57534e; margin-top: 1.2mm; }
            .panel table.facts td.k { width: 22mm; }

            /* ── travellers ──────────────────────────────────────────────────────────────── */
            .group .who { font-size: 6.5pt; font-weight: 700; letter-spacing: 1.1pt; color: #78716c;
                          text-transform: uppercase; margin-bottom: 0.6mm; }
            .group table.facts td.k { width: 24mm; }

            /* ── payment + cancellation ──────────────────────────────────────────────────── */
            .money td.v { font-size: 10pt; font-weight: 700; color: #071c29; }
            .terms { font-size: 7.5pt; color: #2f7a6f; margin-top: 1.2mm; font-weight: 600; }

            /* ── help ────────────────────────────────────────────────────────────────────── */
            .help { border-top: 0.3mm solid #ede0c8; margin-top: 4mm; padding-top: 2mm; font-size: 7.5pt;
                    color: #57534e; }
            .help strong { color: #0a2e42; }

            /* ── the running imprint footer ──────────────────────────────────────────────── */
            #imprint { position: running(imprint); font-size: 6.5pt; color: #a8a29e; line-height: 1.35; }

            .mono { font-family: Inter; letter-spacing: 0.4pt; }
            .accent { color: #e54e30; }
            .muted { color: #a8a29e; }
            """;
}
