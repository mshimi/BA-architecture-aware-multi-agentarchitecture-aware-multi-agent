package com.example.demo.support.internal.application;

import com.example.demo.shared.annotations.UseCase;
import com.example.demo.shared.domain.Ids;
import com.example.demo.support.internal.domain.MessageKind;
import com.example.demo.support.internal.domain.SupportTicket;
import com.example.demo.support.internal.domain.SupportTicketRepository;
import com.example.demo.support.internal.domain.TicketCategory;
import com.example.demo.support.internal.domain.TicketMessage;
import com.example.demo.support.internal.domain.TicketMessageRepository;
import org.springframework.transaction.annotation.Transactional;

/**
 * The storefront contact form: an UNAUTHENTICATED visitor opens a ticket. Each submission mints its own
 * synthetic {@code userId} — the sender has no account (or isn't signed in), so there is no identity to
 * attach and nothing for the one-open-ticket-per-user index to collide on; the ticket lives on the admin
 * desk and the email channel only (the visitor cannot read replies in-app — {@code AdminReplied} mails the
 * denormalized address, which is exactly how a contact form answers). The staff alert rides the existing
 * {@code TicketOpened} event.
 */
@UseCase
public class OpenContactTicketUseCase {

    private final SupportTicketRepository tickets;
    private final TicketMessageRepository messages;

    OpenContactTicketUseCase(SupportTicketRepository tickets, TicketMessageRepository messages) {
        this.tickets = tickets;
        this.messages = messages;
    }

    /** Returns the new ticket id — for the admin flow and tests; the public endpoint deliberately drops it. */
    @Transactional
    public java.util.UUID execute(Command command) {
        var synthetic = Ids.newId();
        String reference = blankToNull(command.bookingReference());
        String body = compose(command, reference);
        SupportTicket ticket = SupportTicket.openByCustomer(synthetic, command.email().trim(),
                command.name().trim(), body, reference,
                reference == null ? TicketCategory.OTHER : TicketCategory.BOOKING);
        tickets.save(ticket);
        messages.save(TicketMessage.of(ticket.id(), synthetic, MessageKind.CUSTOMER_MESSAGE, body));
        return ticket.id();
    }

    /** Subject and reference ride the body — the admin reads one message, not four metadata fields. */
    private static String compose(Command command, String reference) {
        StringBuilder body = new StringBuilder();
        String subject = blankToNull(command.subject());
        if (subject != null) {
            body.append(subject.trim()).append("\n\n");
        }
        if (reference != null) {
            body.append("Booking reference: ").append(reference).append("\n\n");
        }
        return body.append(command.message().trim()).toString();
    }

    private static String blankToNull(String value) {
        return value == null || value.isBlank() ? null : value.trim();
    }

    /** What the public form collects; name/email/message are validated at the web edge. */
    public record Command(String name, String email, String subject, String bookingReference, String message) {
    }
}
