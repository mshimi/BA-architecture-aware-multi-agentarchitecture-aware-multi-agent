package com.example.demo.catalog.internal.application.listeners.logs;

import com.example.demo.catalog.ExcursionEvent;
import com.example.demo.catalog.internal.domain.logs.cancellations.CancellationPolicyLogEntry;
import com.example.demo.catalog.internal.domain.logs.cancellations.CancellationPolicyLogEntryRepository;
import org.springframework.modulith.events.ApplicationModuleListener;
import org.springframework.stereotype.Component;

/**
 * Maintains the {@link CancellationPolicyLogEntry} history from {@link ExcursionEvent}s. Reacts asynchronously,
 * in its own transaction after the excursion's change commits:
 *
 * <ul>
 *   <li>{@link ExcursionEvent.CancellationPolicyAssigned} → records a new active entry (one per policy);</li>
 *   <li>{@link ExcursionEvent.CancellationPolicyUnassigned} → deactivates the matching entry (never deletes it).</li>
 * </ul>
 *
 * <p>Both handlers are idempotent so an event redelivery is harmless: a duplicate "assigned" is ignored when the
 * entry already exists, and {@link CancellationPolicyLogEntry#deactivate()} is a no-op once inactive. Replacing
 * the policy arrives as an unassign of the old one plus an assign of the new one (a fresh id), so the history
 * deactivates the old row and records the new one. The history is a pure projection — it emits no events of its own.
 */
@Component
class CancellationPolicyLogListener {

    private final CancellationPolicyLogEntryRepository log;

    CancellationPolicyLogListener(CancellationPolicyLogEntryRepository log) {
        this.log = log;
    }

    @ApplicationModuleListener
    void on(ExcursionEvent.CancellationPolicyAssigned event) {
        if (log.findById(event.policy().id()).isPresent()) {
            return; // already recorded — ignore redelivery
        }
        log.save(CancellationPolicyLogEntry.activeFrom(event.excursionId(), event.policy()));
    }

    @ApplicationModuleListener
    void on(ExcursionEvent.CancellationPolicyUnassigned event) {
        log.findById(event.policyId()).ifPresent(entry -> {
            entry.deactivate();
            log.save(entry);
        });
    }
}
