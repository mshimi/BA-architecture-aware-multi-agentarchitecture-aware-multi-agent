package com.example.demo.excursionref.internal.domain.reviewpoint;

import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

/** Domain repository (port) for the {@link ReviewPoint} aggregate. */
public interface ReviewPointRepository {

    ReviewPoint save(ReviewPoint point);

    Optional<ReviewPoint> findById(UUID id);

    boolean existsBySlug(String slug);

    /** Every point, active and inactive — the bulk reorder re-sequences the whole list. */
    List<ReviewPoint> findAll();

    void saveAll(Collection<ReviewPoint> points);

    /** The position after the current last one ({@code max(sortOrder) + 1}, {@code 0} on an empty list). */
    int nextSortOrder();
}
