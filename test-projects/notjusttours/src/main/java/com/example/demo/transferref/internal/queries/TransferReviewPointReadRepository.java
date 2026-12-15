package com.example.demo.transferref.internal.queries;

import com.example.demo.transferref.TransferReviewPointView;
import com.example.demo.transferref.internal.domain.transferreviewpoint.TransferReviewPoint;
import java.util.List;
import java.util.UUID;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.Repository;

/**
 * Read-only projection of {@link TransferReviewPoint} into {@link TransferReviewPointView} (CQRS read side).
 * Loads the full list in its final order; the text filter, the active filter and paging are derived in memory
 * by the queries handler, which must also match the JSON route rules (review points are a small reference
 * set). Package-private — used only by the queries handler.
 */
interface TransferReviewPointReadRepository extends Repository<TransferReviewPoint, UUID> {

    String SELECT = "select new com.example.demo.transferref.TransferReviewPointView$Detail("
            + "p.id, p.slug, p.iconKey, p.active, p.sortOrder, p.label, p.routes) "
            + "from TransferReviewPoint p ";

    /** Every point, sort order then slug — the order the active / route lists are returned in. */
    @Query(SELECT + "order by p.sortOrder, p.slug")
    List<TransferReviewPointView.Detail> findAllDetails();
}
