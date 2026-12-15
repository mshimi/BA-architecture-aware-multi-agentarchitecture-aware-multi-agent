package com.example.demo.catalog;

import java.math.BigDecimal;
import java.util.UUID;

/**
 * The review-aggregate SPI the catalog's live projection reads its REAL rating figures through — implemented
 * by the {@code review} module. The direction is deliberately inverted, exactly like
 * {@link SoldSeatsProvider}: review already depends on the catalog (registration facts, seeding facts), so
 * the catalog depending on review directly would close a module cycle; owning the interface here keeps the
 * rating source a pluggable downstream.
 *
 * <p>When no implementation is on the classpath the real figures stay zero and the storefront keeps showing
 * the curated (fake) social proof, exactly as before the review module fed anything.
 */
public interface ExcursionRatingSource {

    /** The excursion's real review aggregate — count 0 and a null average while nothing is submitted. */
    Rating ratingFor(UUID excursionId);

    /** {@code average} is null when {@code count} is 0. */
    record Rating(int count, BigDecimal average) {
    }

    /**
     * An excursion's review aggregate moved — a customer submitted, or an admin seeded / swept a batch.
     * Published by the implementing module; the catalog's live-projection listener recomputes the
     * excursion's materialised card off it. Catalog-owned like the SPI itself, and for the same reason.
     */
    record Changed(UUID excursionId) {
    }
}
