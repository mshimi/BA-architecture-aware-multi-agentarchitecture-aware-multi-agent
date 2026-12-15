package com.example.demo.cart.internal.cart.domain;

import jakarta.persistence.Embeddable;
import java.io.Serializable;
import java.util.UUID;

/**
 * A reference to the excursion an {@link ExcursionCartItem} books: the catalog {@code excursionId} and its
 * {@code slug}. An {@link Embeddable} value object whose columns are named by the embedding entity — the same
 * value-object design as {@code Party} and {@code State}.
 */
@Embeddable
public class ExcursionRef implements Serializable {

    private UUID excursionId;
    private String slug;

    protected ExcursionRef() {
        // for JPA
    }

    private ExcursionRef(UUID excursionId, String slug) {
        this.excursionId = excursionId;
        this.slug = slug;
    }

    public static ExcursionRef of(UUID excursionId, String slug) {
        return new ExcursionRef(excursionId, slug);
    }

    public UUID excursionId() {
        return excursionId;
    }

    public String slug() {
        return slug;
    }
}
