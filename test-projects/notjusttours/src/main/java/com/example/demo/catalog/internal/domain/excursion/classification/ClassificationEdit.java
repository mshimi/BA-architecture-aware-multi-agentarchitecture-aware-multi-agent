package com.example.demo.catalog.internal.domain.excursion.classification;

import com.example.demo.catalog.internal.domain.excursion.classification.ExcursionRefAssignments.BookingFieldAssignment;
import java.util.List;
import java.util.Set;
import java.util.UUID;

/**
 * A (partial) replace of an excursion's {@code excursionref} classification: each field set/replaces that
 * collection, and a {@code null} means "leave it unchanged". Applied by {@link ExcursionRefAssignments#apply}.
 */
public record ClassificationEdit(
        Set<UUID> categories,
        Set<UUID> tags,
        Set<UUID> infoItems,
        Set<UUID> reviewPoints,
        List<BookingFieldAssignment> bookingFields,
        /** The booking-field amendment rule (policy + cut-off); null leaves the current one unchanged. */
        BookingFieldAmendment bookingFieldAmendment) {

    /** A classification edit that changes only the amendment rule. */
    public static ClassificationEdit ofAmendment(BookingFieldAmendment amendment) {
        return new ClassificationEdit(null, null, null, null, null, amendment);
    }
}
