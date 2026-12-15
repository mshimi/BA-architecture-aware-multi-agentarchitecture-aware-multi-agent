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
 * An admin adds a private note (with up to three attachments) — admin-only, never shown to the customer and never
 * notified. It does not change whose turn it is, does not bump the ticket, and raises no event; it only requires the
 * ticket be open. Note attachments are stored private to the ticket's customer (visible to admins).
 */
@UseCase
public class AddTicketNoteUseCase {

    private final SupportTicketRepository tickets;
    private final TicketMessageRepository messages;
    private final AttachmentIngest attachments;

    AddTicketNoteUseCase(SupportTicketRepository tickets, TicketMessageRepository messages,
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
        ticket.requireOpen();

        TicketMessage message = TicketMessage.of(ticket.id(), command.adminId(), MessageKind.ADMIN_NOTE,
                command.body());
        attachments.ingest(message, command.attachments(), ticket.userId());
        messages.save(message);
        return message.id();
    }

    public record Command(UUID ticketId, UUID adminId, String body, List<MultipartFile> attachments) {
    }
}
