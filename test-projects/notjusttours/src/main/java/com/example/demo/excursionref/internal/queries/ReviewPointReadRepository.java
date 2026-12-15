package com.example.demo.excursionref.internal.queries;

import com.example.demo.excursionref.ReviewPointView;
import com.example.demo.excursionref.internal.domain.reviewpoint.ReviewPoint;
import java.util.List;
import java.util.UUID;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.Repository;

/**
 * Read-only projection of {@link ReviewPoint} into {@link ReviewPointView.Detail} (CQRS read side). Loads the full
 * ordered list; active / by-id / search are derived in memory (cached via {@code ExcursionRefDetailCache}).
 */
interface ReviewPointReadRepository extends Repository<ReviewPoint, UUID> {

    String SELECT = "select new com.example.demo.excursionref.ReviewPointView$Detail("
            + "r.id, r.slug, r.iconKey, r.active, r.sortOrder, r.label) from ReviewPoint r ";

    @Query(SELECT + "order by r.sortOrder, r.slug")
    List<ReviewPointView.Detail> findAllDetails();
}
