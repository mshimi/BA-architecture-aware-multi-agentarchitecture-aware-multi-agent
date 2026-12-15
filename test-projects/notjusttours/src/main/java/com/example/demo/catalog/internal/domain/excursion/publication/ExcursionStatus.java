package com.example.demo.catalog.internal.domain.excursion.publication;

import java.util.Collections;
import java.util.EnumMap;
import java.util.EnumSet;
import java.util.Map;
import java.util.Set;

/**
 * The publication lifecycle of an {@link Excursion}.
 *
 * <pre>
 *   DRAFT ──submit──▶ PENDING ──publish──▶ PUBLISHED ──unpublish──▶ UNPUBLISHED ──publish──▶ PUBLISHED
 *                        │
 *                        └──reject──▶ REJECTED ──(edit / resubmit)──▶ DRAFT | PENDING
 * </pre>
 *
 * <p>The allowed transitions below describe the <em>guarded</em> supplier/service flow; an admin override
 * ("set status") may force any target and bypasses {@link #canTransitionTo}. Keeping the legal moves on the
 * enum gives the aggregate a single, declarative place to validate a state change.
 */
public enum ExcursionStatus {

    /** Being authored; not yet submitted. The initial state. */
    DRAFT("Draft"),

    /** Submitted and awaiting admin review. */
    PENDING("Pending review"),

    /** Live and bookable on the storefront. */
    PUBLISHED("Published"),

    /** Was published, then taken down; can be re-published. */
    UNPUBLISHED("Unpublished"),

    /** Review rejected (a rejection note is recorded); the supplier edits and resubmits. */
    REJECTED("Rejected");

    private final String displayName;

    ExcursionStatus(String displayName) {
        this.displayName = displayName;
    }

    public String displayName() {
        return displayName;
    }

    /** Legal next states from each status under the guarded (non-admin-override) flow. */
    private static final Map<ExcursionStatus, Set<ExcursionStatus>> ALLOWED;

    static {
        Map<ExcursionStatus, Set<ExcursionStatus>> moves = new EnumMap<>(ExcursionStatus.class);
        moves.put(DRAFT, EnumSet.of(PENDING));
        moves.put(PENDING, EnumSet.of(PUBLISHED, REJECTED));
        moves.put(PUBLISHED, EnumSet.of(UNPUBLISHED));
        moves.put(UNPUBLISHED, EnumSet.of(PUBLISHED));
        moves.put(REJECTED, EnumSet.of(DRAFT, PENDING));
        ALLOWED = Collections.unmodifiableMap(moves);
    }

    /** The states this status may legally transition to (guarded flow). */
    public Set<ExcursionStatus> allowedTransitions() {
        return ALLOWED.getOrDefault(this, Set.of());
    }

    /** Whether a guarded transition to {@code target} is allowed. */
    public boolean canTransitionTo(ExcursionStatus target) {
        return target != null && allowedTransitions().contains(target);
    }

    /** Live and visible to the public. */
    public boolean isPublished() {
        return this == PUBLISHED;
    }
}