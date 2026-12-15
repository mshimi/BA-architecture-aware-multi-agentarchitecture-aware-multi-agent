package com.example.demo.support.internal.application;

import com.example.demo.shared.annotations.UseCase;
import com.example.demo.support.internal.domain.MessageKind;
import com.example.demo.support.internal.domain.SupportException;
import com.example.demo.support.internal.domain.SupportTicket;
import com.example.demo.support.internal.domain.SupportTicketRepository;
import com.example.demo.support.internal.domain.TicketCategory;
import com.example.demo.support.internal.domain.TicketMessage;
import com.example.demo.support.internal.domain.TicketMessageRepository;
import java.util.List;
import java.util.UUID;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

/**
 * The customer posts a message (with up to three attachments). One transaction: resolve (locked) the customer's single
 * open ticket — none opens a fresh one (booking category + sticky link when posted from a booking context), one
 * appends to it — then insert the {@code CUSTOMER_MESSAGE} row and ingest its attachments. The one-open-ticket-per-user
 * invariant is guarded by the locked lookup plus the partial unique index (migration V2, all environments). The rare
 * concurrent create-create race now fails the losing request rather than leaving two OPEN tickets; retrying it in a
 * fresh transaction is still open (see the note at the save site).
 */
@UseCase
public class PostSupportMessageUseCase {

    private final SupportTicketRepository tickets;
    private final TicketMessageRepository messages;
    private final AttachmentIngest attachments;

    PostSupportMessageUseCase(SupportTicketRepository tickets, TicketMessageRepository messages,
            AttachmentIngest attachments) {
        this.tickets = tickets;
        this.messages = messages;
        this.attachments = attachments;
    }

    @Transactional
    public Posted execute(Command command) {
        if (command.userId() == null) {
            throw new SupportException.NotOwner();
        }
        attachments.validate(command.body(), command.attachments());

        SupportTicket ticket = tickets.lockOpenForUser(command.userId())
                .map(open -> {
                    open.ensureCustomerContact(command.customerEmail(), command.customerName());
                    open.appendCustomerMessage(command.body());
                    return open;
                })
                .orElseGet(() -> SupportTicket.openByCustomer(command.userId(), command.customerEmail(),
                        command.customerName(), command.body(), command.originBookingId(),
                        category(command.originBookingId())));

        // The in-transaction "recover from the create-create race" catch that used to sit here was dead code three
        // times over, so it has been removed rather than left as false reassurance (A1):
        //   1. save() does not flush, so a uq_support_one_open_per_user violation surfaced later — inside the media
        //      writes of attachments.ingest, or at commit — never inside the try;
        //   2. even caught, Postgres aborts the transaction on a constraint error, so the recovery re-query would
        //      itself fail with "current transaction is aborted" — recovery inside the failed transaction cannot
        //      work, whatever it is written to do;
        //   3. the index it claimed to recover from only existed in the dev-profile schema.sql, so in production
        //      the race simply succeeded twice.
        // (3) is fixed: the index ships in migration V2, in every environment, so the race can no longer leave a
        // user with two OPEN tickets — it fails one request instead. Retrying that request in a *fresh*
        // transaction still needs doing; it requires a non-transactional outer bean delegating to this one, since
        // no retry can happen inside the doomed transaction. Tracked in support/docs/application.md A1.
        SupportTicket saved = tickets.save(ticket);

        TicketMessage message = TicketMessage.of(saved.id(), command.userId(), MessageKind.CUSTOMER_MESSAGE,
                command.body());
        attachments.ingest(message, command.attachments(), command.userId());
        messages.save(message);
        return new Posted(saved.id(), message.id());
    }

    private static TicketCategory category(String originBookingId) {
        return originBookingId == null || originBookingId.isBlank() ? TicketCategory.OTHER : TicketCategory.BOOKING;
    }

    /** The acting customer, the message body, up to three attachments, and an optional booking context. */
    public record Command(UUID userId, String customerEmail, String customerName, String body, String originBookingId,
            List<MultipartFile> attachments) {
    }

    /** The affected ticket and the new message. */
    public record Posted(UUID ticketId, UUID messageId) {
    }
}
