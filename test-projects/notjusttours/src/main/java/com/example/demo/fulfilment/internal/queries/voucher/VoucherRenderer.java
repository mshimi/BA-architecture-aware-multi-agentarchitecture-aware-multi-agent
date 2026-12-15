package com.example.demo.fulfilment.internal.queries.voucher;

/**
 * Turns a finished {@link VoucherDocument} into PDF bytes.
 *
 * <p>A port, so the PDF library stays behind it: the read side builds the document and knows nothing about how it
 * is drawn, and swapping the engine is one class. Nothing in this signature mentions PDF beyond the return type,
 * which is deliberate — the caller is choosing "render it", not "render it with openhtmltopdf".
 */
public interface VoucherRenderer {

    /** The document as a PDF. */
    byte[] render(VoucherDocument document);
}
