package com.example.demo.support.internal.domain;

import com.example.demo.support.SupportEvent;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Index;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.UUID;
import lombok.AccessLevel;
import lombok.NoArgsConstructor;
import org.springframework.data.domain.AbstractAggregateRoot;

/**
 * A support conversation — the aggregate root. Deliberately a <strong>small header</strong>: the message thread,
 * attachments and audit log are high-volume child rows persisted independently (their own entities/repositories),
 * not associations on this aggregate. The header owns the conversation's state (status, whose turn, priority,
 * category, subject, the booking link, assignment) and raises the module's {@link SupportEvent}s.
 *
 * <p>The customer's {@code customerEmail}/{@code customerName} are <strong>denormalized</strong> here at creation
 * (captured from the signed-in customer) so the admin inbox and the notification listener have them without any
 * user-directory lookup. A booking link is a plain string reference (no dependency on the booking module).
 *
 * <p>Invariants: exactly one <em>open</em> ticket per user (enforced by a partial unique index + a locked lookup);
 * closure is <strong>terminal</strong> (no reopen — a post after close opens a fresh ticket); writes to a closed
 * ticket raise {@link SupportException.TicketClosed}.
 */
@Entity
@Table(name = "support_tickets", indexes = {
        @Index(name = "idx_support_tickets_user", columnList = "user_id"),
        @Index(name = "idx_support_tickets_inbox", columnList = "status, waiting_state, updated_at"),
        @Index(name = "idx_support_tickets_assigned", columnList = "assigned_admin_id"),
        @Index(name = "idx_support_tickets_booking", columnList = "booking_id")})
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class SupportTicket extends AbstractAggregateRoot<SupportTicket> {

    @Id
    private UUID id;

    @Column(name = "user_id", nullable = false)
    private UUID userId;

    /** Denormalized customer contact, captured at creation. Null on admin-started tickets until the customer posts. */
    @Column(name = "customer_email")
    private String customerEmail;

    @Column(name = "customer_name")
    private String customerName;

    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false)
    private TicketStatus status;

    @Enumerated(EnumType.STRING)
    @Column(name = "waiting_state", nullable = false)
    private WaitingState waitingState;

    @Enumerated(EnumType.STRING)
    @Column(name = "priority", nullable = false)
    private TicketPriority priority;

    @Enumerated(EnumType.STRING)
    @Column(name = "category", nullable = false)
    private TicketCategory category;

    @Column(name = "subject", nullable = false)
    private String subject;

    /** A loose reference to a booking (plain id string), or null. Sticky at creation; admin-editable. */
    @Column(name = "booking_id")
    private String bookingId;

    @Column(name = "assigned_admin_id")
    private UUID assignedAdminId;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    @Column(name = "created_by", nullable = false)
    private UUID createdBy;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    @Column(name = "closed_at")
    private Instant closedAt;

    @Column(name = "closed_by")
    private UUID closedBy;

    private SupportTicket(UUID userId, String customerEmail, String customerName, WaitingState waitingState,
            TicketCategory category, String subject, String bookingId, UUID assignedAdminId, UUID createdBy) {
        Instant now = Instant.now();
        this.id = UUID.randomUUID();
        this.userId = userId;
        this.customerEmail = customerEmail;
        this.customerName = customerName;
        this.status = TicketStatus.OPEN;
        this.waitingState = waitingState;
        this.priority = TicketPriority.NORMAL;
        this.category = category;
        this.subject = subject;
        this.bookingId = bookingId;
        this.assignedAdminId = assignedAdminId;
        this.createdAt = now;
        this.createdBy = createdBy;
        this.updatedAt = now;
    }

    /** Open a ticket from the customer's first message: their turn passes to the admin. */
    public static SupportTicket openByCustomer(UUID userId, String customerEmail, String customerName, String body,
            String bookingId, TicketCategory category) {
        SupportTicket ticket = new SupportTicket(userId, customerEmail, customerName, WaitingState.WAITING_ADMIN,
                category, Subjects.subject(body), bookingId, null, userId);
        ticket.registerEvent(new SupportEvent.TicketOpened(ticket.id, userId, ticket.subject, category.name(), false));
        ticket.registerEvent(new SupportEvent.CustomerMessagePosted(ticket.id, userId, Subjects.excerpt(body)));
        return ticket;
    }

    /** Open a ticket an admin started with a customer: auto-assigned to that admin, the customer's turn. */
    public static SupportTicket openByAdmin(UUID targetUserId, String customerEmail, String customerName, UUID adminId,
            String body, String bookingId, TicketCategory category) {
        SupportTicket ticket = new SupportTicket(targetUserId, customerEmail, customerName, WaitingState.WAITING_CLIENT,
                category, Subjects.subject(body), bookingId, adminId, adminId);
        ticket.registerEvent(new SupportEvent.TicketOpened(ticket.id, targetUserId, ticket.subject, category.name(),
                true));
        ticket.registerEvent(new SupportEvent.AdminReplied(ticket.id, targetUserId, customerEmail, adminId,
                Subjects.excerpt(body)));
        return ticket;
    }

    /** The customer posted another message — their turn passes to the admin. */
    public void appendCustomerMessage(String body) {
        requireOpen();
        this.waitingState = WaitingState.WAITING_ADMIN;
        touch();
        registerEvent(new SupportEvent.CustomerMessagePosted(id, userId, Subjects.excerpt(body)));
    }

    /** An admin replied — the customer's turn; the replying admin is auto-assigned if the ticket was unassigned. */
    public void appendAdminReply(UUID adminId, String body) {
        requireOpen();
        this.waitingState = WaitingState.WAITING_CLIENT;
        if (this.assignedAdminId == null) {
            this.assignedAdminId = adminId;
        }
        touch();
        registerEvent(new SupportEvent.AdminReplied(id, userId, customerEmail, adminId, Subjects.excerpt(body)));
    }

    /** Fill in the customer contact once known (e.g. when the customer first posts on an admin-started ticket). */
    public void ensureCustomerContact(String email, String name) {
        boolean changed = false;
        if (this.customerEmail == null && email != null) {
            this.customerEmail = email;
            changed = true;
        }
        if (this.customerName == null && name != null) {
            this.customerName = name;
            changed = true;
        }
        if (changed) {
            touch();
        }
    }

    /**
     * GDPR erasure for a deleted account: blank the cached identity (email and display name). The userId
     * stays — the iam row behind it is tombstoned, so the id names nobody — and the message BODIES stay too,
     * a deliberate policy: the conversation is the business record of what support promised and did, and it
     * is kept exactly as far as the identity that could tie it to a person is not. Idempotent.
     */
    public boolean eraseCustomerIdentity() {
        if (customerEmail == null && customerName == null) {
            return false;
        }
        this.customerEmail = null;
        this.customerName = null;
        touch();
        return true;
    }

    /** Close the ticket (terminal). Idempotent: closing an already-closed ticket is a no-op with no event. */
    public boolean close(UUID adminId) {
        if (status == TicketStatus.CLOSED) {
            return false;
        }
        this.status = TicketStatus.CLOSED;
        this.closedAt = Instant.now();
        this.closedBy = adminId;
        touch();
        registerEvent(new SupportEvent.TicketClosed(id, userId, adminId));
        return true;
    }

    public void setPriority(TicketPriority newPriority) {
        requireOpen();
        this.priority = newPriority;
        touch();
    }

    public void setCategory(TicketCategory newCategory) {
        requireOpen();
        this.category = newCategory;
        touch();
    }

    public void setSubject(String newSubject) {
        requireOpen();
        String trimmed = newSubject == null ? "" : newSubject.strip();
        if (trimmed.isEmpty()) {
            throw new SupportException.EmptyMessage();
        }
        if (trimmed.codePointCount(0, trimmed.length()) > Subjects.MAX_ADMIN_SUBJECT) {
            throw new SupportException.SubjectTooLong();
        }
        this.subject = trimmed;
        touch();
    }

    public void setBookingLink(String newBookingId) {
        requireOpen();
        this.bookingId = newBookingId;
        touch();
    }

    public void setAssignment(UUID newAssignedAdminId) {
        requireOpen();
        this.assignedAdminId = newAssignedAdminId;
        touch();
    }

    public void setWaitingState(WaitingState newWaitingState) {
        requireOpen();
        this.waitingState = newWaitingState;
        touch();
    }

    /** Guard for every write to an open ticket. */
    public void requireOpen() {
        if (status == TicketStatus.CLOSED) {
            throw new SupportException.TicketClosed(id);
        }
    }

    private void touch() {
        this.updatedAt = Instant.now();
    }

    public UUID id() {
        return id;
    }

    public UUID userId() {
        return userId;
    }

    public String customerEmail() {
        return customerEmail;
    }

    public String customerName() {
        return customerName;
    }

    public TicketStatus status() {
        return status;
    }

    public WaitingState waitingState() {
        return waitingState;
    }

    public TicketPriority priority() {
        return priority;
    }

    public TicketCategory category() {
        return category;
    }

    public String subject() {
        return subject;
    }

    public String bookingId() {
        return bookingId;
    }

    public UUID assignedAdminId() {
        return assignedAdminId;
    }

    public Instant createdAt() {
        return createdAt;
    }

    public Instant updatedAt() {
        return updatedAt;
    }

    public Instant closedAt() {
        return closedAt;
    }

    public boolean isClosed() {
        return status == TicketStatus.CLOSED;
    }
}
