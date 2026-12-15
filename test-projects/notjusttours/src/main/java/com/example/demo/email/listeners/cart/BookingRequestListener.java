package com.example.demo.email.listeners.cart;

import com.example.demo.cart.OrderEvent;
import com.example.demo.cart.RequestedOrder;
import com.example.demo.email.application.EmailMessages;
import com.example.demo.email.domain.EmailSender;
import com.example.demo.email.external.CustomerGateway;
import com.example.demo.email.external.IamGateway;
import com.example.demo.email.external.OrdersGateway;
import com.example.demo.email.external.SupplierGateway;
import com.example.demo.language.Language;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.stream.Collectors;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.modulith.events.ApplicationModuleListener;
import org.springframework.stereotype.Component;

/**
 * The ON-REQUEST conversation's mails (docs/features/on-request-booking.md §6.5), riding the cart module's
 * order events and pulling the frozen {@code RequestedOrder} snapshot back per send:
 *
 * <ul>
 *   <li>{@code ConfirmationRequested} → the supplier's "please confirm" (one mail per distinct supplier on
 *       the order) + the customer's "we're checking availability".</li>
 *   <li>{@code RequestAccepted} → the customer's "confirmed — complete your payment" with the deep link.</li>
 *   <li>{@code RequestDeclined} → the customer's apology, carrying the supplier's note when one exists.</li>
 *   <li>{@code RequestLapsed} → the supplier's stand-down notice (they said yes; the customer never paid).</li>
 *   <li>{@code Expired} of an unanswered request → the same apology as a decline (silence is a no —
 *       nothing was charged either way); every other expiry is not this listener's business.</li>
 * </ul>
 *
 * <p>Recipients resolve at send time; a missing mailbox or a vanished snapshot skips the send rather than
 * failing the listener — the same policy as {@code FulfilmentListener}.
 */
@Component
class BookingRequestListener {

    private static final Logger log = LoggerFactory.getLogger(BookingRequestListener.class);

    private final EmailSender emails;
    private final EmailMessages messages;
    private final IamGateway users;
    private final CustomerGateway customers;
    private final SupplierGateway suppliers;
    private final OrdersGateway orders;

    BookingRequestListener(EmailSender emails, EmailMessages messages, IamGateway users,
            CustomerGateway customers, SupplierGateway suppliers, OrdersGateway orders) {
        this.emails = emails;
        this.messages = messages;
        this.users = users;
        this.customers = customers;
        this.suppliers = suppliers;
        this.orders = orders;
    }

    @ApplicationModuleListener
    void on(OrderEvent.ConfirmationRequested event) {
        orders.requestSnapshot(event.orderId()).ifPresentOrElse(request -> {
            sendSupplierRequests(request);
            sendToCustomer(request, (recipient, language) -> messages.bookingRequestReceived(
                    recipient.email(), language, recipient.displayName(), request.reference(),
                    excursionNames(request, language), firstDate(request), request.answerUntil()));
        }, () -> log.warn("order {}: no request snapshot — booking-request mails skipped", event.orderId()));
    }

    @ApplicationModuleListener
    void on(OrderEvent.RequestAccepted event) {
        orders.requestSnapshot(event.orderId()).ifPresent(request ->
                sendToCustomer(request, (recipient, language) -> messages.bookingRequestConfirmed(
                        recipient.email(), language, recipient.displayName(), request.reference(),
                        excursionNames(request, language), firstDate(request), request.confirmedUntil())));
    }

    @ApplicationModuleListener
    void on(OrderEvent.RequestDeclined event) {
        orders.requestSnapshot(event.orderId()).ifPresent(request ->
                sendToCustomer(request, (recipient, language) -> messages.bookingRequestDeclined(
                        recipient.email(), language, recipient.displayName(), request.reference(),
                        excursionNames(request, language), firstDate(request), request.answerNote())));
    }

    @ApplicationModuleListener
    void on(OrderEvent.RequestLapsed event) {
        // The supplier had said yes — stand their capacity down, per supplier like the request itself.
        orders.requestSnapshot(event.orderId()).ifPresent(request ->
                linesBySupplier(request).forEach((supplierId, lines) ->
                        suppliers.reservationContact(supplierId).ifPresentOrElse(
                                contact -> emails.send(messages.supplierRequestLapsed(contact.email(),
                                        contact.companyName(), request.reference(),
                                        names(lines, Language.ENGLISH), lines.get(0).departureDate())),
                                () -> log.warn("order {}: no reservation address for supplier {} — lapse notice "
                                        + "skipped", request.reference(), supplierId))));
    }

    @ApplicationModuleListener
    void on(OrderEvent.RequestWithdrawn event) {
        // The customer walked away before paying — tell every supplier no answer is needed anymore
        // (and to release capacity, if they had already said yes). No customer mail: they just clicked it.
        orders.requestSnapshot(event.orderId()).ifPresent(request ->
                linesBySupplier(request).forEach((supplierId, lines) ->
                        suppliers.reservationContact(supplierId).ifPresentOrElse(
                                contact -> emails.send(messages.supplierRequestWithdrawn(contact.email(),
                                        contact.companyName(), request.reference(),
                                        names(lines, Language.ENGLISH), lines.get(0).departureDate())),
                                () -> log.warn("order {}: no reservation address for supplier {} — withdrawal "
                                        + "notice skipped", request.reference(), supplierId))));
    }

    /**
     * An unanswered request that ran out its clock — silence is a no, and the customer deserves the same
     * apology a decline sends. The snapshot's status filters this to the request branch: an instant order's
     * expiry has no snapshot at all, and an answered one leaves through its own event.
     */
    @ApplicationModuleListener
    void on(OrderEvent.Expired event) {
        orders.requestSnapshot(event.orderId())
                .filter(request -> "EXPIRED".equals(request.status()) && request.answerNote() == null
                        && request.confirmedUntil() == null)
                .ifPresent(request -> sendToCustomer(request, (recipient, language) ->
                        messages.bookingRequestDeclined(recipient.email(), language, recipient.displayName(),
                                request.reference(), excursionNames(request, language), firstDate(request), null)));
    }

    // ── helpers ──────────────────────────────────────────────────────────────────────────────────────────

    /** One "please confirm" per distinct supplier, listing that supplier's lines. */
    private void sendSupplierRequests(RequestedOrder request) {
        linesBySupplier(request).forEach((supplierId, lines) ->
                suppliers.reservationContact(supplierId).ifPresentOrElse(
                        contact -> {
                            RequestedOrder.Line first = lines.get(0);
                            emails.send(messages.supplierBookingRequest(contact.email(), contact.companyName(),
                                    request.reference(), names(lines, Language.ENGLISH), first.departureDate(),
                                    first.timeSlot(), party(first), request.answerUntil()));
                        },
                        () -> log.warn("order {}: no reservation address for supplier {} — booking request mail "
                                + "skipped (ops must relay it)", request.reference(), supplierId)));
    }

    private void sendToCustomer(RequestedOrder request, CustomerMail mail) {
        users.findRecipient(request.ownerId()).ifPresentOrElse(
                recipient -> {
                    Language language = customers.preferredLanguage(request.ownerId()).orElse(null);
                    emails.send(mail.compose(recipient, language));
                },
                () -> log.warn("order {}: no reachable address for owner {} — request mail skipped",
                        request.reference(), request.ownerId()));
    }

    private interface CustomerMail {
        com.example.demo.email.domain.EmailMessage compose(IamGateway.Recipient recipient, Language language);
    }

    /** The lines grouped by supplier; a line whose supplier no longer resolves goes unmailed (ops relays). */
    private static Map<UUID, List<RequestedOrder.Line>> linesBySupplier(RequestedOrder request) {
        return request.lines().stream()
                .filter(line -> line.supplierId() != null)
                .collect(Collectors.groupingBy(RequestedOrder.Line::supplierId, LinkedHashMap::new,
                        Collectors.toList()));
    }

    private static String excursionNames(RequestedOrder request, Language language) {
        return names(request.lines(), language);
    }

    /** The lines' display names in {@code language}, " + "-joined; the frozen slug stands in for a lost card. */
    private static String names(List<RequestedOrder.Line> lines, Language language) {
        return lines.stream()
                .map(line -> line.title() != null && line.title().get(language) != null
                        ? line.title().get(language)
                        : humanize(line.excursionSlug()))
                .distinct()
                .collect(Collectors.joining(" + "));
    }

    private static String humanize(String slug) {
        if (slug == null || slug.isBlank()) {
            return "";
        }
        String words = slug.replace('-', ' ').replace('_', ' ').trim();
        return Character.toUpperCase(words.charAt(0)) + words.substring(1);
    }

    private static java.time.LocalDate firstDate(RequestedOrder request) {
        return request.lines().isEmpty() ? null : request.lines().get(0).departureDate();
    }

    /** "2 adults, 1 child (age 7)" — composed here so its plural rules stay out of the templates. */
    private static String party(RequestedOrder.Line line) {
        int adults = line.party() == null ? 0 : line.party().adults();
        List<Integer> children = line.party() == null ? List.of() : line.party().children();
        StringBuilder text = new StringBuilder(adults + (adults == 1 ? " adult" : " adults"));
        if (!children.isEmpty()) {
            text.append(", ").append(children.size()).append(children.size() == 1 ? " child" : " children")
                    .append(" (age").append(children.size() == 1 ? " " : "s ")
                    .append(children.stream().map(String::valueOf).collect(Collectors.joining(", ")))
                    .append(')');
        }
        return text.toString();
    }
}
