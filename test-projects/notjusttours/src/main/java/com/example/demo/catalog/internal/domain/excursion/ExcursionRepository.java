package com.example.demo.catalog.internal.domain.excursion;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

/**
 * Domain repository (port) for the {@link Excursion} aggregate. Framework-agnostic; an adapter under
 * {@code internal/infrastructure} implements it over Spring Data JPA.
 */
public interface ExcursionRepository {

    Excursion save(Excursion excursion);

    Optional<Excursion> findById(UUID id);

    /** Whether the excursion exists — the cheap 404 guard for sub-resources that never load the aggregate. */
    boolean existsById(UUID id);

    /** Load the excursion with the given (canonical) slug, if any. */
    Optional<Excursion> findBySlug(String slug);

    /** Resolve a (canonical) slug to its excursion id without loading the aggregate — the hot quoting path. */
    Optional<UUID> findIdBySlug(String slug);

    /** Whether an excursion already uses the given (canonical) slug. */
    boolean existsBySlug(String slug);

    /**
     * Whether an excursion <em>other than</em> {@code excludeId} already uses the given slug — the uniqueness
     * check for a re-slug, so re-deriving the same slug for the excursion being edited is not a false conflict.
     */
    boolean existsBySlugAndIdNot(String slug, UUID excludeId);

    /** Ids of excursions whose scheduled go-live moment has arrived (publish_at <= now, not yet published). */
    List<UUID> findIdsDueForScheduledPublish(java.time.Instant now);

    // ── Find by assigned excursionref (used to reconcile when a reference is deactivated) ─────────────

    /** Ids of excursions that currently reference the given category. */
    List<UUID> findIdsWithCategory(UUID categoryId);

    /** Ids of excursions that currently reference the given tag. */
    List<UUID> findIdsWithTag(UUID tagId);

    /** Ids of excursions that currently reference the given info item. */
    List<UUID> findIdsWithInfoItem(UUID infoItemId);

    /** Ids of excursions that currently reference the given review point. */
    List<UUID> findIdsWithReviewPoint(UUID reviewPointId);

    /** Ids of excursions that currently reference the given booking field. */
    List<UUID> findIdsWithBookingField(UUID bookingFieldId);

    /** Ids of excursions that currently have a per-area transfer rule for the given (geography) area. */
    List<UUID> findIdsWithTransferArea(UUID areaId);

    /** Ids of the given supplier's currently-published excursions (used to take them offline on deactivation). */
    List<UUID> findPublishedIdsBySupplier(UUID supplierId);
}
