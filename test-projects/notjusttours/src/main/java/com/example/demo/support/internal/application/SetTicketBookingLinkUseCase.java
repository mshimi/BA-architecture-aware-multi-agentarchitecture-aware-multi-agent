package com.example.demo.support.internal.application;

import com.example.demo.shared.annotations.UseCase;
import com.example.demo.support.internal.domain.TicketAuditType;
import java.util.Objects;
import java.util.UUID;
import org.springframework.transaction.annotation.Transactional;

/** Admin sets or clears the booking a ticket is linked to (a plain id string; open only) — audited; no-op if unchanged. */
@UseCase
public class SetTicketBookingLinkUseCase {

    private final MetadataEdit edit;

    SetTicketBookingLinkUseCase(MetadataEdit edit) {
        this.edit = edit;
    }

    @Transactional
    public void execute(Command command) {
        edit.apply(command.ticketId(), command.adminId(), TicketAuditType.BOOKING_LINK_CHANGED, true, ticket -> {
            String old = ticket.bookingId();
            if (Objects.equals(old, command.bookingId())) {
                return null;
            }
            ticket.setBookingLink(command.bookingId());
            return new MetadataEdit.Result(old, command.bookingId());
        });
    }

    /** {@code bookingId} null clears the link. */
    public record Command(UUID ticketId, UUID adminId, String bookingId) {
    }
}
