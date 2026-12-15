package com.example.demo.support.internal.queries;

import com.example.demo.shared.annotations.Queries;
import com.example.demo.support.internal.domain.SupportException;
import com.example.demo.support.internal.domain.SupportTicket;
import com.example.demo.support.internal.domain.SupportTicketRepository;
import com.example.demo.support.internal.domain.TicketAuditRepository;
import com.example.demo.support.internal.domain.TicketMessage;
import com.example.demo.support.internal.domain.TicketMessageRepository;
import com.example.demo.support.internal.domain.TicketStatus;
import com.example.demo.support.internal.domain.WaitingState;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.transaction.annotation.Transactional;

/**
 * The support read side — folds tickets + messages + audit into view records (never the aggregate). Serves the
 * customer chat (notes excluded) and the admin inbox / detail (notes included).
 */
@Queries
public class SupportQueriesHandler {

    private final SupportTicketRepository tickets;
    private final TicketMessageRepository messages;
    private final TicketAuditRepository audit;

    SupportQueriesHandler(SupportTicketRepository tickets, TicketMessageRepository messages,
            TicketAuditRepository audit) {
        this.tickets = tickets;
        this.messages = messages;
        this.audit = audit;
    }

    /** The customer's chat: their open ticket's thread (notes excluded), or an empty view when none is open. */
    @Transactional(readOnly = true)
    public ChatView myChat(UUID userId) {
        return tickets.findOpenForUser(userId)
                .map(ticket -> ChatView.of(ticket.id(), ticket.status(), ticket.waitingState(),
                        customerVisible(messages.findByTicket(ticket.id()))))
                .orElseGet(ChatView::none);
    }

    /** Customer-visible messages on the open ticket created after {@code since} — the poll. Empty when none is open. */
    @Transactional(readOnly = true)
    public List<MessageView> myNewMessages(UUID userId, Instant since) {
        return tickets.findOpenForUser(userId)
                .map(ticket -> customerVisible(messages.findByTicketNewerThan(ticket.id(), since)))
                .orElseGet(List::of);
    }

    /** The lean chat status for the storefront's "new reply" badge (no thread). */
    @Transactional(readOnly = true)
    public ChatStatusView myChatStatus(UUID userId) {
        return tickets.findOpenForUser(userId)
                .map(ticket -> new ChatStatusView(true, ticket.status(), ticket.waitingState()))
                .orElseGet(ChatStatusView::none);
    }

    /** The admin inbox — matching ticket headers, newest-activity-first, one page (null filter = any). */
    @Transactional(readOnly = true)
    public InboxPage inbox(TicketStatus status, WaitingState waitingState, UUID assignedAdminId, int page, int size) {
        SupportTicketRepository.Page result = tickets.inbox(status, waitingState, assignedAdminId, page, size);
        Map<UUID, TicketMessage> lastMessages = messages.latestConversationMessages(
                result.rows().stream().map(SupportTicket::id).toList());
        List<InboxRowView> rows = result.rows().stream()
                .map(ticket -> new InboxRowView(TicketHeaderView.from(ticket),
                        lastMessage(lastMessages.get(ticket.id()))))
                .toList();
        return new InboxPage(rows, result.total(), result.page(), result.size());
    }

    private static LastMessageView lastMessage(TicketMessage message) {
        return message == null ? null : LastMessageView.from(message);
    }

    /** Lean open-backlog counts for the admin console's support notification badge (no rows loaded). */
    @Transactional(readOnly = true)
    public InboxStatsView inboxStats() {
        return new InboxStatsView(tickets.countOpen(), tickets.countOpenAwaitingAdmin());
    }

    /** The admin ticket detail — header + full thread (notes included) + audit log (newest-first). */
    @Transactional(readOnly = true)
    public TicketDetailView ticketDetail(UUID ticketId) {
        SupportTicket ticket = tickets.findById(ticketId)
                .orElseThrow(() -> new SupportException.TicketNotFound(ticketId));
        List<MessageView> thread = messages.findByTicket(ticketId).stream().map(MessageView::from).toList();
        List<AuditView> auditLog = audit.findByTicket(ticketId).stream().map(AuditView::from).toList();
        return new TicketDetailView(TicketHeaderView.from(ticket), thread, auditLog);
    }

    private static List<MessageView> customerVisible(List<TicketMessage> thread) {
        return thread.stream()
                .filter(message -> !message.kind().isNote())
                .map(MessageView::from)
                .toList();
    }
}

