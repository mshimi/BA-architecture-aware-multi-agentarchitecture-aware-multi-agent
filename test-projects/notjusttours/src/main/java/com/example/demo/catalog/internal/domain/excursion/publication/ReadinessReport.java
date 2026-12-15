package com.example.demo.catalog.internal.domain.excursion.publication;

import java.util.List;

/**
 * The (non-persistent) outcome of evaluating an excursion for publication: the {@link PublishRequirement}s it does
 * not yet satisfy (the <em>structural</em> checklist, computed by the aggregate) plus any
 * {@code invalidReferences} — external references (supplier / city / transfer areas / classification) that no
 * longer exist or are inactive. The reference issues are filled in by the application layer (they need the owning
 * modules' read APIs), so a report produced by the aggregate alone carries none. The excursion is ready to
 * publish only when <em>both</em> lists are empty.
 *
 * @param missing           the still-unmet structural requirements, in the order the checklist reported them
 * @param invalidReferences human-readable messages for references that do not exist / are not active
 */
public record ReadinessReport(List<PublishRequirement> missing, List<String> invalidReferences) {

    public ReadinessReport {
        missing = List.copyOf(missing);
        invalidReferences = List.copyOf(invalidReferences);
    }

    /** A structural-only report (no reference validation applied yet). */
    public ReadinessReport(List<PublishRequirement> missing) {
        this(missing, List.of());
    }

    /** Whether the excursion satisfies every publish requirement and all its references are active. */
    public boolean ready() {
        return missing.isEmpty() && invalidReferences.isEmpty();
    }

    /** A copy of this report with the given reference issues attached (the application-layer enrichment). */
    public ReadinessReport withInvalidReferences(List<String> invalidReferences) {
        return new ReadinessReport(missing, invalidReferences);
    }
}
