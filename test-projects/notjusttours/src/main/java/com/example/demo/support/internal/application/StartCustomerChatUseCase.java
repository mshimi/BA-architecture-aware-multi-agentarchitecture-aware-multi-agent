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
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

/**
 * An admin starts a conversation with a customer (or replies into their existing open one). Contextual: the admin is
 * messaging a customer they are already looking at (e.g. from a booking / customer screen), so the target's
 * identity — id, email, name — is supplied on the command and denormalized onto the ticket. If the customer has no
 * open ticket, a fresh one is opened <em>by the admin</em> (assigned to them, the customer's turn); otherwise the
 * message appends as an admin reply. Same singleton guard as the customer post. Fires {@code AdminReplied}.
 */
@UseCase
public class StartCustomerChatUseCase {

    private final SupportTicketRepository tickets;
    private final TicketMessageRepository messages;
    private final AttachmentIngest attachments;

    StartCustomerChatUseCase(SupportTicketRepository tickets, TicketMessageRepository messages,
            AttachmentIngest attachments) {
        this.tickets = tickets;
        this.messages = messages;
        this.attachments = attachments;
    }

    @Transactional
    public UUID execute(Command command) {
        if (command.targetUserId() == null) {
            throw new SupportException.NotOwner();
        }
        attachments.validate(command.body(), command.attachments());

        SupportTicket ticket = tickets.lockOpenForUser(command.targetUserId())
                .map(open -> {
                    open.ensureCustomerContact(command.targetEmail(), command.targetName());
                    open.appendAdminReply(command.adminId(), command.body());
                    return open;
                })
                .orElseGet(() -> SupportTicket.openByAdmin(command.targetUserId(), command.targetEmail(),
                        command.targetName(), command.adminId(), command.body(), command.originBookingId(),
                        category(command.originBookingId())));

        SupportTicket saved;
        try {
            saved = tickets.save(ticket);
        } catch (DataIntegrityViolationException race) {
            SupportTicket open = tickets.lockOpenForUser(command.targetUserId()).orElseThrow(() -> race);
            open.ensureCustomerContact(command.targetEmail(), command.targetName());
            open.appendAdminReply(command.adminId(), command.body());
            saved = tickets.save(open);
        }

        TicketMessage message = TicketMessage.of(saved.id(), command.adminId(), MessageKind.ADMIN_REPLY,
                command.body());
        attachments.ingest(message, command.attachments(), command.targetUserId());
        messages.save(message);
        return saved.id();
    }

    private static TicketCategory category(String originBookingId) {
        return originBookingId == null || originBookingId.isBlank() ? TicketCategory.OTHER : TicketCategory.BOOKING;
    }

    /** The acting admin, the target customer's identity (supplied from context), the message and optional context. */
    public record Command(UUID adminId, UUID targetUserId, String targetEmail, String targetName, String body,
            String originBookingId, List<MultipartFile> attachments) {
    }
}
