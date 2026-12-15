package com.example.demo.markup;

import java.time.Instant;
import java.util.UUID;

/**
 * Domain events published by the {@code markup} module. A single {@link Changed} event covers every write
 * (create / deactivate): the module's own resolver cache invalidates on it, and downstream projections
 * (storefront "from" prices) can re-derive.
 *
 * <p>It carries no scope detail on purpose — consumers re-derive from authoritative state rather than diff,
 * which keeps the contract trivial and the payload tiny (an id fits the Modulith {@code event_publication}
 * serialized-event column). Sealed: the write-event set is closed.
 */
public sealed interface MarkupEvent {

    /** When the event occurred. */
    Instant occurredAt();

    /** The active markup set changed (a row was created or deactivated). {@code markupId} is for audit/debug. */
    record Changed(UUID markupId, Instant occurredAt) implements MarkupEvent {
        public Changed(UUID markupId) {
            this(markupId, Instant.now());
        }
    }
}
