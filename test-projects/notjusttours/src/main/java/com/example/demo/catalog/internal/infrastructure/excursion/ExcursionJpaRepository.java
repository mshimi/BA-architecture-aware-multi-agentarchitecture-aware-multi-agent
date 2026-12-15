package com.example.demo.catalog.internal.infrastructure.excursion;

import com.example.demo.catalog.internal.domain.excursion.Excursion;
import com.example.demo.catalog.internal.domain.excursion.publication.ExcursionStatus;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

/** Spring Data repository for {@link Excursion}. Package-private — used only by the adapter. */
interface ExcursionJpaRepository extends JpaRepository<Excursion, UUID> {

    /** Scheduled go-lives that are due: the moment passed and the excursion is still not published. */
    @Query("select e.id from Excursion e where e.publishAt <= :now")
    List<UUID> findIdsDueForScheduledPublish(@Param("now") java.time.Instant now);

    /** The slug lives on the embedded {@code Slug} value object ({@code slug.value} → the {@code slug} column). */
    @Query("select count(e) > 0 from Excursion e where e.slug.value = :slug")
    boolean existsBySlug(@Param("slug") String slug);

    @Query("select count(e) > 0 from Excursion e where e.slug.value = :slug and e.id <> :id")
    boolean existsBySlugAndIdNot(@Param("slug") String slug, @Param("id") UUID id);

    @Query("select e from Excursion e where e.slug.value = :slug")
    Optional<Excursion> findBySlug(@Param("slug") String slug);

    /** Id-only slug resolution — the hot quoting path caches this instead of loading the whole row. */
    @Query("select e.id from Excursion e where e.slug.value = :slug")
    Optional<UUID> findIdBySlug(@Param("slug") String slug);

    // ── Assigned-reference lookups over the jsonb id columns (Postgres) ───────────────────────────────
    // The simple id sets are jsonb arrays of UUID strings, so jsonb_exists(col, '<uuid>') matches; booking
    // fields are an array of objects, so we scan for the element whose bookingFieldId equals the id.

    @Query(value = "select id from excursions where jsonb_exists(category_ids, :refId)", nativeQuery = true)
    List<UUID> findIdsWithCategory(@Param("refId") String refId);

    @Query(value = "select id from excursions where jsonb_exists(tag_ids, :refId)", nativeQuery = true)
    List<UUID> findIdsWithTag(@Param("refId") String refId);

    @Query(value = "select id from excursions where jsonb_exists(info_item_ids, :refId)", nativeQuery = true)
    List<UUID> findIdsWithInfoItem(@Param("refId") String refId);

    @Query(value = "select id from excursions where jsonb_exists(review_point_ids, :refId)", nativeQuery = true)
    List<UUID> findIdsWithReviewPoint(@Param("refId") String refId);

    @Query(value = "select id from excursions where booking_fields is not null and exists ("
            + "select 1 from jsonb_array_elements(booking_fields) bf where bf ->> 'bookingFieldId' = :refId)",
            nativeQuery = true)
    List<UUID> findIdsWithBookingField(@Param("refId") String refId);

    @Query(value = "select id from excursions where area_transfers is not null and exists ("
            + "select 1 from jsonb_array_elements(area_transfers) t where t ->> 'areaId' = :areaId)",
            nativeQuery = true)
    List<UUID> findIdsWithTransferArea(@Param("areaId") String areaId);

    /** Supplier + status live in the embedded {@code SupplierInfo} / {@code Publication} value objects. */
    @Query("select e.id from Excursion e where e.supplier.supplierId = :supplierId and e.publication.status = :status")
    List<UUID> findIdsBySupplierAndStatus(@Param("supplierId") UUID supplierId, @Param("status") ExcursionStatus status);
}
