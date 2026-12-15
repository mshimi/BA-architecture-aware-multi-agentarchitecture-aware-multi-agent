package com.example.demo.getyourguide.internal.domain.product;

import java.util.UUID;

/**
 * Stable source excursion identity, optional draft attendance, optional private package and the
 * destination captured from the source; never a LiveExcursion row ID.
 */
public record ExcursionMapping(UUID excursionId, DraftAttendance attendance, PrivatePackage privatePackage, Destination destination) {
    public ExcursionMapping(UUID excursionId, DraftAttendance attendance, PrivatePackage privatePackage) { this(excursionId, attendance, privatePackage, null); }
    public ExcursionMapping(UUID excursionId, DraftAttendance attendance) { this(excursionId, attendance, null, null); }
    /** Older persisted drafts may have no attendance yet. */
    public ExcursionMapping(UUID excursionId) { this(excursionId, null, null, null); }
    /** Same source and attendance with the destination filled in; identity and package are untouched. */
    public ExcursionMapping withDestination(Destination value) { return new ExcursionMapping(excursionId, attendance, privatePackage, value); }
}
