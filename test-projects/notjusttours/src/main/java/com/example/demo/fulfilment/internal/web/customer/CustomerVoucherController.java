package com.example.demo.fulfilment.internal.web.customer;

import com.example.demo.fulfilment.BookingVoucherDocuments;
import com.example.demo.fulfilment.internal.queries.voucher.VoucherPdfReader;
import com.example.demo.language.Language;
import com.example.demo.security.CurrentCustomer;
import com.example.demo.security.UserRole;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

/**
 * The customer downloads their travel voucher.
 *
 * <p>Owner-scoped like every other booking read here: a reference that is not theirs answers <strong>404</strong>,
 * exactly as one that does not exist would. Not 403 — {@code BKG-XXXXXX} is short enough to guess, and a 403 would
 * confirm which guesses were right.
 *
 * <p>Every status gets a document. A completed trip is a receipt somebody files for expenses; a cancelled one is
 * the record of what was called off and what came back. Only the cancelled document differs, and it differs by
 * omission — no QR, a warning band, and {@code -cancelled} in the filename, so a saved copy can never be mistaken
 * for a live pass.
 *
 * <p>{@code inline} rather than {@code attachment}: the common case is holding a phone up at a kerb, and the
 * browser's own viewer offers a save button for everyone else.
 */
@RestController("fulfilmentCustomerVoucherController")
@RequestMapping("/api/customer/fulfilment/bookings")
class CustomerVoucherController {

    private final BookingVoucherDocuments vouchers;

    CustomerVoucherController(BookingVoucherDocuments vouchers) {
        this.vouchers = vouchers;
    }

    /**
     * @param lang an ISO 639-1 code ({@code de}, {@code uk}) — optional; without it the customer's saved
     *             preference decides, and English is the floor. Taken as a String and converted here because
     *             Spring's enum binding wants the constant name, while every other language parameter in this
     *             codebase speaks codes.
     */
    @GetMapping(value = "/{reference}/voucher.pdf", produces = MediaType.APPLICATION_PDF_VALUE)
    ResponseEntity<byte[]> voucher(@CurrentCustomer UserRole.CustomerRole customer,
            @PathVariable String reference,
            @RequestParam(required = false) String lang) {

        BookingVoucherDocuments.Rendered rendered = vouchers.render(reference, customer.id(), language(lang))
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "No booking " + reference));

        return ResponseEntity.ok()
                .contentType(MediaType.APPLICATION_PDF)
                .header(HttpHeaders.CONTENT_DISPOSITION, ContentDisposition.inline()
                        .filename(rendered.filename()).build().toString())
                // Never a shared cache: the body carries passport numbers.
                .header(HttpHeaders.CACHE_CONTROL, "private, no-store")
                .body(rendered.pdf());
    }

    private static Language language(String code) {
        return code == null || code.isBlank() ? null : Language.fromCode(code);
    }

    /**
     * A language the storefront does not ship is the caller's mistake, not a server fault — the same mapping
     * {@code FaqFrontendController} makes for the same reason. A silent fallback would hide a frontend bug.
     */
    @ExceptionHandler(IllegalArgumentException.class)
    ResponseEntity<Void> onUnsupportedLanguage() {
        return ResponseEntity.badRequest().build();
    }

    /** Too many renders at once — ask again shortly rather than queue behind a queue. */
    @ExceptionHandler(VoucherPdfReader.VoucherOverloaded.class)
    ResponseEntity<Void> onOverloaded() {
        return ResponseEntity.status(HttpStatus.SERVICE_UNAVAILABLE)
                .header(HttpHeaders.RETRY_AFTER, "5")
                .build();
    }
}
