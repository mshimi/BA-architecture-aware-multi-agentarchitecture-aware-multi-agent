package com.example.demo.fulfilment;

import com.example.demo.language.Language;
import java.util.Optional;
import java.util.UUID;

/**
 * Renders a booking's travel voucher as a PDF.
 *
 * <p>Public because {@code email} needs it: the booking-confirmation mail attaches the same document the customer
 * can download. It is deliberately a <strong>pull</strong> — {@code email} already depends on this module (it
 * listens to {@code FulfilmentEvent}), so calling in travels along an arrow that exists, whereas pushing the PDF
 * out on an event would both reverse that arrow and put passport numbers into the event-publication table.
 *
 * <p>Owner-scoped by signature: a caller must say whose booking it is, and a reference that is not theirs answers
 * empty exactly like one that does not exist. Nothing here reveals whether a reference is real.
 */
public interface BookingVoucherDocuments {

    /**
     * The voucher for {@code reference}, or empty when no such booking is owned by {@code ownerId}.
     *
     * @param language the language to render in, or null to use the customer's saved preference (English when
     *                 they have none)
     */
    Optional<Rendered> render(String reference, UUID ownerId, Language language);

    /** The finished document and the name it should be saved under. */
    record Rendered(byte[] pdf, String filename) {
    }
}
