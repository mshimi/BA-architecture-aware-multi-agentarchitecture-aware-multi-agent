package com.example.demo.email.listeners.fulfilment;

import com.example.demo.email.application.EmailMessages;
import com.example.demo.email.domain.EmailSender;
import com.example.demo.email.external.CustomerGateway;
import com.example.demo.email.external.FulfilmentGateway;
import com.example.demo.email.external.IamGateway;
import com.example.demo.email.external.SupplierGateway;
import com.example.demo.fulfilment.FulfilmentEvent;
import com.example.demo.fulfilment.RideEvent;
import com.example.demo.fulfilment.TripEvent;
import com.example.demo.language.Language;
import com.example.demo.shared.domain.i18n.Translated;
import com.example.demo.shared.domain.money.Money;
import java.time.LocalDateTime;
import java.util.Map;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.modulith.events.ApplicationModuleListener;
import org.springframework.stereotype.Component;

/**
 * The fulfilment lifecycle's mails: the booking confirmation on {@code BookingCreated} — the first
 * mail of a purchase, with the {@code BKG-} reference the customer tracks everything under — the review
 * invitation on {@code TripCompleted} and {@code RideCompleted} (once per completed transfer leg), the warm
 * "how was it?" with the link straight to the review form,
 * the pickup details on every {@code PickupTimeSet} (trip and ride alike — first announcement and every
 * correction send the same mail, which is why its copy states the time as it now stands), and the one
 * non-customer mail here: the supplier's stand-down notice on {@code TripCancelled}/{@code RideCancelled},
 * sent to the company's reservation inbox when they already held the booking.
 *
 * <p>Recipients are resolved at send time (events carry only the owner's id, never an address); an account
 * that is gone, or one with no address, skips the send rather than failing the listener — a missing mailbox
 * must not make the event publication retry forever. {@code @ApplicationModuleListener} — async, own
 * transaction, after commit.
 */
@Component
class FulfilmentListener {

    private static final Logger log = LoggerFactory.getLogger(FulfilmentListener.class);

    private final EmailSender emails;
    private final EmailMessages messages;
    private final IamGateway users;
    private final CustomerGateway customers;
    private final SupplierGateway suppliers;
    private final FulfilmentGateway vouchers;

    FulfilmentListener(EmailSender emails, EmailMessages messages, IamGateway users, CustomerGateway customers,
            SupplierGateway suppliers, FulfilmentGateway vouchers) {
        this.emails = emails;
        this.messages = messages;
        this.users = users;
        this.customers = customers;
        this.suppliers = suppliers;
        this.vouchers = vouchers;
    }

    /**
     * The confirmation, with the travel voucher attached.
     *
     * <p>The attachment is not decoration: the download endpoint renders live, so it reflects a pickup time
     * announced yesterday rather than what was promised at purchase. This PDF is the only copy of what the
     * customer was told on the day they booked, and a mailbox keeps it.
     *
     * <p>Its language is resolved once and passed to both the mail and the voucher, so the two can never be in
     * different languages. A voucher that cannot be rendered is absent, never fatal — see {@link
     * com.example.demo.email.external.FulfilmentGateway}.
     */
    @ApplicationModuleListener
    void on(FulfilmentEvent.BookingCreated event) {
        users.findRecipient(event.ownerId()).ifPresentOrElse(
                recipient -> {
                    Language language = customers.preferredLanguage(event.ownerId()).orElse(null);
                    emails.send(messages.bookingConfirmation(
                                    recipient.email(),
                                    language,
                                    recipient.displayName(),
                                    event.reference(),
                                    event.orderReference(),
                                    event.sales())
                            .with(vouchers.voucher(event.reference(), event.ownerId(), language).orElse(null)));
                },
                () -> log.warn("booking {}: no reachable address for owner {} — confirmation mail skipped",
                        event.reference(), event.ownerId()));
    }

    @ApplicationModuleListener
    void on(TripEvent.TripCompleted event) {
        users.findRecipient(event.ownerId()).ifPresentOrElse(
                recipient -> emails.send(messages.reviewInvitation(
                        recipient.email(),
                        customers.preferredLanguage(event.ownerId()).orElse(null),
                        recipient.displayName(),
                        event.reference())),
                () -> log.warn("booking {}: no reachable address for owner {} — review invitation skipped",
                        event.reference(), event.ownerId()));
    }

    /**
     * The transfer twin — same invitation, same link: the review page opens whichever legs have run. Once
     * per completed leg, deliberately: a round trip's return may run days later (or never), and each mail
     * lands at the moment its ride became reviewable.
     */
    @ApplicationModuleListener
    void on(RideEvent.RideCompleted event) {
        users.findRecipient(event.ownerId()).ifPresentOrElse(
                recipient -> emails.send(messages.reviewInvitation(
                        recipient.email(),
                        customers.preferredLanguage(event.ownerId()).orElse(null),
                        recipient.displayName(),
                        event.reference())),
                () -> log.warn("booking {}: no reachable address for owner {} — review invitation skipped",
                        event.reference(), event.ownerId()));
    }

    @ApplicationModuleListener
    void on(TripEvent.PickupTimeSet event) {
        sendPickupDetails(event.reference(), event.ownerId(), event.pickupAt(), event.pickupPoint());
    }

    @ApplicationModuleListener
    void on(RideEvent.PickupTimeSet event) {
        sendPickupDetails(event.reference(), event.ownerId(), event.pickupAt(), event.pickupPoint());
    }

    private void sendPickupDetails(String reference, UUID ownerId, LocalDateTime pickupAt,
            Translated<String> pickupPoint) {
        users.findRecipient(ownerId).ifPresentOrElse(
                recipient -> {
                    Language language = customers.preferredLanguage(ownerId).orElse(null);
                    emails.send(messages.pickupDetails(recipient.email(), language, recipient.displayName(),
                            reference, pickupAt, placeName(pickupPoint, language), null));
                },
                () -> log.warn("booking {}: no reachable address for owner {} — pickup details skipped",
                        reference, ownerId));
    }

    /**
     * The group's forming place moved — where to go now, in the customer's own language. Same recipient
     * resolution and same skip-on-missing-mailbox rule as every mail here.
     */
    @ApplicationModuleListener
    void on(TripEvent.MeetingPointChanged event) {
        users.findRecipient(event.ownerId()).ifPresentOrElse(
                recipient -> {
                    Language language = customers.preferredLanguage(event.ownerId()).orElse(null);
                    emails.send(messages.meetingPointChanged(recipient.email(), language,
                            recipient.displayName(), event.reference(),
                            placeName(event.meetingPoint(), language), event.address()));
                },
                () -> log.warn("booking {}: no reachable address for owner {} — meeting-point change skipped",
                        event.reference(), event.ownerId()));
    }

    @ApplicationModuleListener
    void on(TripEvent.TripCancelled event) {
        sendSupplierCancellation(event.reference(), event.supplierId(), event.supplierAlreadyInformed(),
                event.supplierOwed(), event.supplierReleased());
    }

    @ApplicationModuleListener
    void on(RideEvent.RideCancelled event) {
        sendSupplierCancellation(event.reference(), event.supplierId(), event.supplierAlreadyInformed(),
                event.supplierOwed(), event.supplierReleased());
    }

    /**
     * The stand-down notice. Only when the company already held the booking — {@code supplierAlreadyInformed}
     * is true from SENT onward; a DRAFT they never saw and a DECLINED they already walked away from get no
     * word, because there is nothing to stand down from.
     */
    private void sendSupplierCancellation(String reference, UUID supplierId, boolean supplierAlreadyInformed,
            Money supplierOwed, Money supplierReleased) {
        if (!supplierAlreadyInformed) {
            return; // they never held it — a notice would only confuse the dispatch desk
        }
        suppliers.reservationContact(supplierId).ifPresentOrElse(
                contact -> emails.send(messages.supplierCancellation(contact.email(), contact.companyName(),
                        reference, supplierOwed, supplierReleased)),
                () -> log.warn("booking {}: no reservation address for supplier {} — cancellation notice skipped",
                        reference, supplierId));
    }

    /** The frozen place name in the recipient's language, English then anything as the fallback ladder. */
    private static String placeName(Translated<String> name, Language language) {
        if (name == null || name.raw().isEmpty()) {
            return null;
        }
        Map<Language, String> raw = name.raw();
        if (language != null && raw.get(language) != null) {
            return raw.get(language);
        }
        return raw.getOrDefault(Language.ENGLISH, raw.values().iterator().next());
    }
}
