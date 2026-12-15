package com.example.demo.support.internal.application;

import com.example.demo.shared.annotations.UseCase;
import com.example.demo.support.internal.domain.MessageKind;
import com.example.demo.support.internal.domain.SupportException;
import com.example.demo.support.internal.domain.SupportTicket;
import com.example.demo.support.internal.domain.SupportTicketRepository;
import com.example.demo.support.internal.domain.TicketMessage;
import com.example.demo.support.internal.domain.TicketMessageRepository;
import java.util.List;
import java.util.UUID;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

/**
 * An admin replies to the customer (with up to three attachments) — the customer's turn, and the replying admin is
 * auto-assigned if the ticket was unassigned. Raises {@code AdminReplied}. Rejected on a closed ticket
 * ({@code TicketClosed} → 409). Attachments are stored private to the ticket's customer.
 */
@UseCase
public class ReplyToTicketUseCase {

    private final SupportTicketRepository tickets;
    private final TicketMessageRepository messages;
    private final AttachmentIngest attachments;

    ReplyToTicketUseCase(SupportTicketRepository tickets, TicketMessageRepository messages,
            AttachmentIngest attachments) {
        this.tickets = tickets;
        this.messages = messages;
        this.attachments = attachments;
    }

    @Transactional
    public UUID execute(Command command) {
        attachments.validate(command.body(), command.attachments());
        SupportTicket ticket = tickets.findById(command.ticketId())
                .orElseThrow(() -> new SupportException.TicketNotFound(command.ticketId()));
        ticket.appendAdminReply(command.adminId(), command.body());
        tickets.save(ticket);

        TicketMessage message = TicketMessage.of(ticket.id(), command.adminId(), MessageKind.ADMIN_REPLY,
                command.body());
        attachments.ingest(message, command.attachments(), ticket.userId());
        messages.save(message);
        return message.id();
    }

    public record Command(UUID ticketId, UUID adminId, String body, List<MultipartFile> attachments) {
    }
}
