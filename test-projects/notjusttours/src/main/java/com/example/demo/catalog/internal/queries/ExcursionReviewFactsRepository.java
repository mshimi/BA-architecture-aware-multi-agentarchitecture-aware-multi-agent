package com.example.demo.catalog.internal.queries;

import com.example.demo.catalog.internal.domain.excursion.Excursion;
import com.example.demo.catalog.internal.domain.live.State;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.Repository;
import org.springframework.data.repository.query.Param;

/** Read-only lookups behind {@link ExcursionReviewFactsHandler}. Package-private. */
interface ExcursionReviewFactsRepository extends Repository<Excursion, UUID> {

    boolean existsById(UUID id);

    /**
     * The excursion's assigned review-point ids (the JSON column) — a list of zero or one rows, whose one
     * element may itself be null (an excursion that never had points assigned). NOT {@code Optional<Set>}:
     * Spring Data reads a declared collection as "many rows of the element type" and tries to convert the
     * row's whole set into one UUID, which blows up on the first real call. The outer {@code List} is the
     * row axis; the inner {@code Set} is the column value, untouched.
     */
    @Query("select e.refAssignments.reviewPointIds from Excursion e where e.id = :id")
    List<Set<UUID>> reviewPointIdsOf(@Param("id") UUID id);

    /** The excursion's own review-point arrangement (the JSON column) — same one-row-maybe-null shape as above. */
    @Query("select e.refAssignments.reviewPointOrder from Excursion e where e.id = :id")
    List<List<UUID>> reviewPointOrderOf(@Param("id") UUID id);

    /** The current LIVE storefront row's id — empty when the excursion is off sale (V13 guarantees ≤ 1). */
    @Query("select l.id from LiveExcursion l where l.excursionId = :id and l.state = :live")
    Optional<UUID> liveExcursionIdOf(@Param("id") UUID id, @Param("live") State live);

    /** The excursion's URL slug — the identity the storefront (and a review row) joins on. */
    @Query("select e.slug.value from Excursion e where e.id = :id")
    Optional<String> slugOf(@Param("id") UUID id);

    /** The owning supplier — non-null in the schema. */
    @Query("select e.supplier.supplierId from Excursion e where e.id = :id")
    Optional<UUID> supplierIdOf(@Param("id") UUID id);
}