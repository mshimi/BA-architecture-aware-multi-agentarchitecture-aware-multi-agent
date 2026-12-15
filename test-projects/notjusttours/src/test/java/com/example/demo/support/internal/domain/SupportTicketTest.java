package com.example.demo.support.internal.domain;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.UUID;
import org.junit.jupiter.api.Test;

/** The {@link SupportTicket} aggregate's lifecycle and guards (pure — no persistence). */
class SupportTicketTest {

    private static final UUID USER = UUID.randomUUID();
    private static final UUID ADMIN = UUID.randomUUID();

    @Test
    void openByCustomerStartsOpenAwaitingTheAdmin() {
        SupportTicket ticket = SupportTicket.openByCustomer(USER, "u@example.com", "Uma", "My payment failed", null,
                TicketCategory.PAYMENT);

        assertThat(ticket.status()).isEqualTo(TicketStatus.OPEN);
        assertThat(ticket.waitingState()).isEqualTo(WaitingState.WAITING_ADMIN);
        assertThat(ticket.priority()).isEqualTo(TicketPriority.NORMAL);
        assertThat(ticket.category()).isEqualTo(TicketCategory.PAYMENT);
        assertThat(ticket.subject()).isEqualTo("My payment failed");
        assertThat(ticket.userId()).isEqualTo(USER);
        assertThat(ticket.customerEmail()).isEqualTo("u@example.com");
        assertThat(ticket.assignedAdminId()).isNull();
    }

    @Test
    void openByAdminIsAssignedAndAwaitsTheClient() {
        SupportTicket ticket = SupportTicket.openByAdmin(USER, "u@example.com", "Uma", ADMIN, "Following up", null,
                TicketCategory.OTHER);

        assertThat(ticket.waitingState()).isEqualTo(WaitingState.WAITING_CLIENT);
        assertThat(ticket.assignedAdminId()).isEqualTo(ADMIN);
    }

    @Test
    void aCustomerReplyFlipsTheTurnToTheAdmin() {
        SupportTicket ticket = SupportTicket.openByAdmin(USER, "u@example.com", "Uma", ADMIN, "Hi", null,
                TicketCategory.OTHER);
        ticket.appendCustomerMessage("thanks!");

        assertThat(ticket.waitingState()).isEqualTo(WaitingState.WAITING_ADMIN);
    }

    @Test
    void anAdminReplyAutoAssignsAnUnassignedTicket() {
        SupportTicket ticket = SupportTicket.openByCustomer(USER, "u@example.com", "Uma", "help", null,
                TicketCategory.OTHER);
        assertThat(ticket.assignedAdminId()).isNull();

        ticket.appendAdminReply(ADMIN, "on it");

        assertThat(ticket.waitingState()).isEqualTo(WaitingState.WAITING_CLIENT);
        assertThat(ticket.assignedAdminId()).isEqualTo(ADMIN);
    }

    @Test
    void closeIsTerminalAndIdempotent() {
        SupportTicket ticket = SupportTicket.openByCustomer(USER, "u@example.com", "Uma", "help", null,
                TicketCategory.OTHER);

        assertThat(ticket.close(ADMIN)).isTrue();
        assertThat(ticket.isClosed()).isTrue();
        assertThat(ticket.close(ADMIN)).isFalse(); // idempotent, no-op
    }

    @Test
    void writingToAClosedTicketIsRejected() {
        SupportTicket ticket = SupportTicket.openByCustomer(USER, "u@example.com", "Uma", "help", null,
                TicketCategory.OTHER);
        ticket.close(ADMIN);

        assertThatThrownBy(() -> ticket.appendCustomerMessage("more"))
                .isInstanceOf(SupportException.TicketClosed.class);
        assertThatThrownBy(() -> ticket.setPriority(TicketPriority.HIGH))
                .isInstanceOf(SupportException.TicketClosed.class);
    }

    @Test
    void subjectEditsAreValidated() {
        SupportTicket ticket = SupportTicket.openByCustomer(USER, "u@example.com", "Uma", "help", null,
                TicketCategory.OTHER);

        assertThatThrownBy(() -> ticket.setSubject("   ")).isInstanceOf(SupportException.EmptyMessage.class);
        assertThatThrownBy(() -> ticket.setSubject("x".repeat(201)))
                .isInstanceOf(SupportException.SubjectTooLong.class);

        ticket.setSubject("  Refund request  ");
        assertThat(ticket.subject()).isEqualTo("Refund request");
    }
}
