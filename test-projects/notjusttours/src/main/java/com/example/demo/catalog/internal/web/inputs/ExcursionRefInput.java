package com.example.demo.catalog.internal.web.inputs;

import jakarta.validation.Valid;
import java.util.List;
import java.util.Set;
import java.util.UUID;

/**
 * Optional excursionref classification for the excursion — its categories, tags, info-items, review-points and
 * booking-field assignments. Every part is optional; omit or leave empty to classify nothing.
 */
public class ExcursionRefInput {

    /** Assigned category ids. */
    public Set<UUID> categories;

    /** Assigned tag ids. */
    public Set<UUID> tags;

    /** Assigned info-item ids. */
    public Set<UUID> infoItems;

    /** Assigned review-point ids. */
    public Set<UUID> reviewPoints;

    /** Assigned booking fields (sort order is derived by the domain, never supplied here). */
    @Valid
    public List<BookingFieldInput> bookingFields;
}
