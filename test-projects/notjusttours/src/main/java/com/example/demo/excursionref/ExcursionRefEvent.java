package com.example.demo.excursionref;

import java.time.Instant;
import java.util.UUID;

/**
 * Domain events emitted by the {@code excursionref} aggregates. Two events per aggregate:
 *
 * <ul>
 *   <li><strong>{@code XxxStateChanged}</strong> — the catch-all "this reference changed", fired on
 *       <em>every</em> mutation (create / rename / activation / type / image change). Consumers that must
 *       react to any change track this one signal (e.g. the catalog's deactivation reconciliation, which
 *       re-reads the current active state).</li>
 *   <li><strong>{@code XxxContentChanged}</strong> — the finer "the reference's <em>content</em> changed",
 *       fired on create and content edits (rename / text / type / image) but <em>not</em> on
 *       activate / deactivate. For consumers that only care about content (e.g. the read-side cache).</li>
 * </ul>
 *
 * <p>Plus one <strong>batch</strong> event per ordered list — {@code CategoriesReordered},
 * {@code InfoItemsReordered}, {@code ReviewPointsReordered} — published by the reorder handler when a whole list is
 * re-sequenced in one transaction. Nothing outside this module reacts to a reorder (positions are read, not
 * reconciled), so a per-row {@code StateChanged} would only have written N event_publication rows; the batch
 * event exists for the module's own read-side cache.
 *
 * <p>Sealed so consumers can exhaustively {@code switch}. The per-aggregate events are published automatically
 * when the aggregate is saved (each extends {@code AbstractAggregateRoot} and {@code registerEvent}s these); the
 * batch events are published by the application service.
 */
public sealed interface ExcursionRefEvent {

    /** When the change occurred. */
    Instant occurredAt();

    /** A category was created or changed. */
    record CategoryStateChanged(UUID categoryId, Instant occurredAt) implements ExcursionRefEvent {
        public CategoryStateChanged(UUID categoryId) {
            this(categoryId, Instant.now());
        }
    }

    /** A category's content changed — created or a content edit (rename / cover image), not an activation. */
    record CategoryContentChanged(UUID categoryId, Instant occurredAt) implements ExcursionRefEvent {
        public CategoryContentChanged(UUID categoryId) {
            this(categoryId, Instant.now());
        }
    }

    /** A tag was created or changed. */
    record TagStateChanged(UUID tagId, Instant occurredAt) implements ExcursionRefEvent {
        public TagStateChanged(UUID tagId) {
            this(tagId, Instant.now());
        }
    }

    /** A tag's content changed — created or renamed, not an activation. */
    record TagContentChanged(UUID tagId, Instant occurredAt) implements ExcursionRefEvent {
        public TagContentChanged(UUID tagId) {
            this(tagId, Instant.now());
        }
    }

    /** An info item was created or changed. */
    record InfoItemStateChanged(UUID infoItemId, Instant occurredAt) implements ExcursionRefEvent {
        public InfoItemStateChanged(UUID infoItemId) {
            this(infoItemId, Instant.now());
        }
    }

    /** An info item's content changed — created or a content edit (text / type), not an activation. */
    record InfoItemContentChanged(UUID infoItemId, Instant occurredAt) implements ExcursionRefEvent {
        public InfoItemContentChanged(UUID infoItemId) {
            this(infoItemId, Instant.now());
        }
    }

    /** A review point was created or changed. */
    record ReviewPointStateChanged(UUID reviewPointId, Instant occurredAt) implements ExcursionRefEvent {
        public ReviewPointStateChanged(UUID reviewPointId) {
            this(reviewPointId, Instant.now());
        }
    }

    /** A review point's content changed — created or updated (label / icon), not an activation. */
    record ReviewPointContentChanged(UUID reviewPointId, Instant occurredAt) implements ExcursionRefEvent {
        public ReviewPointContentChanged(UUID reviewPointId) {
            this(reviewPointId, Instant.now());
        }
    }

    /** A booking field was created or changed. */
    record BookingFieldStateChanged(UUID bookingFieldId, Instant occurredAt) implements ExcursionRefEvent {
        public BookingFieldStateChanged(UUID bookingFieldId) {
            this(bookingFieldId, Instant.now());
        }
    }

    /** A booking field's content changed — created or a content edit (content / config), not an activation. */
    record BookingFieldContentChanged(UUID bookingFieldId, Instant occurredAt) implements ExcursionRefEvent {
        public BookingFieldContentChanged(UUID bookingFieldId) {
            this(bookingFieldId, Instant.now());
        }
    }

    /** The whole category list was re-sequenced in one transaction (positions 0..n-1). */
    record CategoriesReordered(Instant occurredAt) implements ExcursionRefEvent {
        public CategoriesReordered() {
            this(Instant.now());
        }
    }

    /** The info items of one type were re-sequenced in one transaction (positions 0..n-1 within the type). */
    record InfoItemsReordered(InfoType type, Instant occurredAt) implements ExcursionRefEvent {
        public InfoItemsReordered(InfoType type) {
            this(type, Instant.now());
        }
    }

    /** The whole review-point list was re-sequenced in one transaction (positions 0..n-1). */
    record ReviewPointsReordered(Instant occurredAt) implements ExcursionRefEvent {
        public ReviewPointsReordered() {
            this(Instant.now());
        }
    }
}
