package com.example.demo.support.internal.application;

import com.example.demo.iam.IamEvent;
import com.example.demo.support.internal.domain.SupportTicket;
import com.example.demo.support.internal.domain.SupportTicketRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.modulith.events.ApplicationModuleListener;
import org.springframework.stereotype.Component;

/**
 * GDPR erasure for the support side of a deleted account: every ticket the user ever opened loses its cached
 * identity (email, display name), and a still-open ticket is closed — the account behind the conversation is
 * gone, so there is nobody left to answer. The message BODIES stay, deliberately: they are the business
 * record of what support promised and did, and keeping them is exactly as defensible as the identity
 * pointing at a person is gone. The userId also stays — the iam row is tombstoned, so it names nobody.
 *
 * <p>Closes on the aggregate directly rather than through {@code CloseTicketUseCase}: that path writes an
 * admin-action audit line, and this is a system consequence, not an admin's decision. Idempotent — a
 * redelivered event finds blanked, closed tickets and changes nothing.
 */
@Component
class SupportPiiErasureListener {

    private static final Logger log = LoggerFactory.getLogger(SupportPiiErasureListener.class);

    private final SupportTicketRepository tickets;

    SupportPiiErasureListener(SupportTicketRepository tickets) {
        this.tickets = tickets;
    }

    @ApplicationModuleListener
    void on(IamEvent.UserDeleted event) {
        int erased = 0;
        for (SupportTicket ticket : tickets.findAllForUser(event.userId())) {
            boolean changed = ticket.eraseCustomerIdentity();
            changed |= ticket.close(null);
            if (changed) {
                tickets.save(ticket);
                erased++;
            }
        }
        if (erased > 0) {
            log.info("Support erasure: blanked identity on {} ticket(s) of deleted user {}", erased,
                    event.userId());
        }
    }
}
