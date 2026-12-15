package com.example.demo.catalog.internal.application.listeners.logs;

import com.example.demo.catalog.ExcursionEvent;
import com.example.demo.catalog.internal.domain.logs.areatransfers.AreaTransferLogEntry;
import com.example.demo.catalog.internal.domain.logs.areatransfers.AreaTransferLogEntryRepository;
import org.springframework.modulith.events.ApplicationModuleListener;
import org.springframework.stereotype.Component;

/**
 * Maintains the {@link AreaTransferLogEntry} history from {@link ExcursionEvent}s. Reacts asynchronously, in
 * its own transaction after the excursion's change commits:
 *
 * <ul>
 *   <li>{@link ExcursionEvent.AreaTransferAssigned} → records a new active entry (one per transfer rule);</li>
 *   <li>{@link ExcursionEvent.AreaTransferUnassigned} → deactivates the matching entry (never deletes it).</li>
 * </ul>
 *
 * <p>Both handlers are idempotent so an event redelivery is harmless: a duplicate "assigned" is ignored when
 * the entry already exists, and {@link AreaTransferLogEntry#deactivate()} is a no-op once inactive. The history
 * is a pure projection — it emits no events of its own.
 */
@Component
class AreaTransferLogListener {

    private final AreaTransferLogEntryRepository log;

    AreaTransferLogListener(AreaTransferLogEntryRepository log) {
        this.log = log;
    }

    @ApplicationModuleListener
    void on(ExcursionEvent.AreaTransferAssigned event) {
        if (log.findById(event.transfer().id()).isPresent()) {
            return; // already recorded — ignore redelivery
        }
        log.save(AreaTransferLogEntry.activeFrom(event.excursionId(), event.transfer()));
    }

    @ApplicationModuleListener
    void on(ExcursionEvent.AreaTransferUnassigned event) {
        log.findById(event.transferId()).ifPresent(entry -> {
            entry.deactivate();
            log.save(entry);
        });
    }
}
