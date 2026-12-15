package com.example.demo.fulfilment.internal.domain.excursion;

import jakarta.persistence.Column;
import jakarta.persistence.Embeddable;
import java.util.UUID;

/**
 * What a trip is and who runs it — the excursion's id and slug as they read when sold, and the supplier
 * running it. The supplier is here rather than on the booking: a goodwill trip may be run by a different
 * company from the original.
 */
@Embeddable
public class ExcursionRef {

    /** Which excursion, kept for tracing back to the catalog. */
    @Column(name = "excursion_id")
    private UUID excursionId;

    /** Its slug as it read when sold — what a link still has to resolve. */
    @Column(name = "excursion_slug")
    private String slug;

    /** The company running the trip. */
    @Column(name = "supplier_id")
    private UUID supplierId;

    /** The running supplier — never customer-facing; the admin surface links the company by it. */
    public UUID supplierId() {
        return supplierId;
    }

    /** Which excursion — the read surface; a client joins its review by this id. */
    public UUID excursionId() {
        return excursionId;
    }

    /** Its slug as sold — what a customer-facing link resolves. */
    public String slug() {
        return slug;
    }

    public static ExcursionRef of(UUID excursionId, String slug, UUID supplierId) {
        ExcursionRef ref = new ExcursionRef();
        ref.excursionId = excursionId;
        ref.slug = slug;
        ref.supplierId = supplierId;
        return ref;
    }
}
