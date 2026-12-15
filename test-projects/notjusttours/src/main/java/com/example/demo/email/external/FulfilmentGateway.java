package com.example.demo.email.external;

import com.example.demo.email.domain.EmailAttachment;
import com.example.demo.fulfilment.BookingVoucherDocuments;
import com.example.demo.language.Language;
import java.util.Optional;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

/**
 * Anti-corruption gateway to the {@code fulfilment} module — the only place this module asks for a rendered
 * travel voucher.
 *
 * <p>A <strong>pull</strong>, deliberately. This module already depends on {@code fulfilment} because it listens
 * to its events, so reading back along that arrow costs nothing. Having {@code fulfilment} push the PDF out on an
 * event instead would reverse the dependency and, worse, put a document containing passport numbers into the
 * event-publication table, where it would sit at rest for as long as the retry registry keeps it.
 *
 * <p><strong>Never throws.</strong> An absent or unrenderable voucher answers empty, because the caller's job is
 * to send a booking confirmation and a missing attachment must not stop that. The confirmation carries the
 * reference the customer needs; the document is the nice-to-have.
 */
@Component
public class FulfilmentGateway {

    private static final Logger log = LoggerFactory.getLogger(FulfilmentGateway.class);

    private static final String PDF = "application/pdf";

    private final BookingVoucherDocuments vouchers;

    FulfilmentGateway(BookingVoucherDocuments vouchers) {
        this.vouchers = vouchers;
    }

    /**
     * The booking's voucher as an attachment, or empty when it cannot be produced.
     *
     * @param language the language the mail itself is being written in, so the two cannot disagree
     */
    public Optional<EmailAttachment> voucher(String reference, UUID ownerId, Language language) {
        try {
            return vouchers.render(reference, ownerId, language)
                    .map(rendered -> new EmailAttachment(rendered.filename(), PDF, rendered.pdf()));
        } catch (RuntimeException failure) {
            // Rendering is a lot of machinery — fonts, a QR, a PDF engine — and none of it is worth a customer
            // not being told their booking reference. Logged at warn so it is findable, swallowed so the mail goes.
            log.warn("booking {}: the voucher could not be rendered — sending the confirmation without it",
                    reference, failure);
            return Optional.empty();
        }
    }
}
