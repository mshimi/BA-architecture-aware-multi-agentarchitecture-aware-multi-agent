package com.example.demo.catalog.internal.application.listeners.logs;

import com.example.demo.catalog.ExcursionEvent;
import com.example.demo.catalog.internal.domain.logs.childrenpolicies.ChildrenPolicyLogEntry;
import com.example.demo.catalog.internal.domain.logs.childrenpolicies.ChildrenPolicyLogEntryRepository;
import org.springframework.modulith.events.ApplicationModuleListener;
import org.springframework.stereotype.Component;

/**
 * Maintains the {@link ChildrenPolicyLogEntry} history from {@link ExcursionEvent}s. Reacts asynchronously, in
 * its own transaction after the excursion's change commits:
 *
 * <ul>
 *   <li>{@link ExcursionEvent.ChildrenPolicyAssigned} → records a new active entry (one per children policy);</li>
 *   <li>{@link ExcursionEvent.ChildrenPolicyUnassigned} → deactivates the matching entry (never deletes it).</li>
 * </ul>
 *
 * <p>Both handlers are idempotent so an event redelivery is harmless: a duplicate "assigned" is ignored when the
 * entry already exists, and {@link ChildrenPolicyLogEntry#deactivate()} is a no-op once inactive. A wholesale
 * replace of the policies arrives as an unassign of every old policy plus an assign of every new one (new
 * policies get fresh ids), so the history deactivates the old rows and records the new ones. The history is a
 * pure projection — it emits no events of its own.
 */
@Component
class ChildrenPolicyLogListener {

    private final ChildrenPolicyLogEntryRepository log;

    ChildrenPolicyLogListener(ChildrenPolicyLogEntryRepository log) {
        this.log = log;
    }

    @ApplicationModuleListener
    void on(ExcursionEvent.ChildrenPolicyAssigned event) {
        if (log.findById(event.policy().id()).isPresent()) {
            return; // already recorded — ignore redelivery
        }
        log.save(ChildrenPolicyLogEntry.activeFrom(event.excursionId(), event.policy()));
    }

    @ApplicationModuleListener
    void on(ExcursionEvent.ChildrenPolicyUnassigned event) {
        log.findById(event.policyId()).ifPresent(entry -> {
            entry.deactivate();
            log.save(entry);
        });
    }
}
