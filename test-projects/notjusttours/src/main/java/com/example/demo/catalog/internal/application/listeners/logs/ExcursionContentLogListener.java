package com.example.demo.catalog.internal.application.listeners.logs;

import com.example.demo.catalog.ExcursionEvent;
import com.example.demo.catalog.internal.domain.logs.content.ExcursionContentLogEntry;
import com.example.demo.catalog.internal.domain.logs.content.ExcursionContentLogEntryRepository;
import org.springframework.modulith.events.ApplicationModuleListener;
import org.springframework.stereotype.Component;

/**
 * Records the {@link ExcursionContentLogEntry} content history from {@link ExcursionEvent.ContentChanged}.
 * Reacts asynchronously, in its own transaction after the excursion's change commits: each event appends one
 * new version snapshot. The history is a pure projection — it emits no events of its own.
 */
@Component
class ExcursionContentLogListener {

    private final ExcursionContentLogEntryRepository log;

    ExcursionContentLogListener(ExcursionContentLogEntryRepository log) {
        this.log = log;
    }

    @ApplicationModuleListener
    void on(ExcursionEvent.ContentChanged event) {
        log.save(ExcursionContentLogEntry.of(event.excursionId(), event.content()));
    }
}
