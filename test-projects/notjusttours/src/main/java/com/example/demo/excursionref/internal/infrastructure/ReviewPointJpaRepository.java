package com.example.demo.excursionref.internal.infrastructure;

import com.example.demo.excursionref.internal.domain.reviewpoint.ReviewPoint;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

/** Spring Data repository for {@link ReviewPoint}. Package-private — used only by the adapter. */
interface ReviewPointJpaRepository extends JpaRepository<ReviewPoint, UUID> {

    boolean existsBySlug(String slug);

    /** {@code max(sortOrder) + 1}; {@code 0} on an empty table. */
    @Query("select coalesce(max(p.sortOrder), -1) + 1 from ReviewPoint p")
    int nextSortOrder();
}
