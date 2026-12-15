package com.example.demo.catalog.internal.infrastructure.excursion;

import com.example.demo.catalog.internal.domain.excursion.Excursion;
import com.example.demo.catalog.internal.domain.excursion.ExcursionRepository;
import com.example.demo.catalog.internal.domain.excursion.publication.ExcursionStatus;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.stereotype.Repository;

/** Persistence adapter implementing {@link ExcursionRepository} over {@link ExcursionJpaRepository}. */
@Repository
class ExcursionRepositoryAdapter implements ExcursionRepository {

    private final ExcursionJpaRepository jpa;

    ExcursionRepositoryAdapter(ExcursionJpaRepository jpa) {
        this.jpa = jpa;
    }

    @Override
    public Excursion save(Excursion excursion) {
        return jpa.save(excursion);
    }

    @Override
    public Optional<Excursion> findById(UUID id) {
        return jpa.findById(id);
    }

    @Override
    public boolean existsById(UUID id) {
        return jpa.existsById(id);
    }

    @Override
    public Optional<Excursion> findBySlug(String slug) {
        return jpa.findBySlug(slug);
    }

    @Override
    public Optional<UUID> findIdBySlug(String slug) {
        return jpa.findIdBySlug(slug);
    }

    @Override
    public boolean existsBySlug(String slug) {
        return jpa.existsBySlug(slug);
    }

    @Override
    public boolean existsBySlugAndIdNot(String slug, UUID excludeId) {
        return jpa.existsBySlugAndIdNot(slug, excludeId);
    }

    @Override
    public java.util.List<UUID> findIdsDueForScheduledPublish(java.time.Instant now) {
        return jpa.findIdsDueForScheduledPublish(now);
    }

    @Override
    public List<UUID> findIdsWithCategory(UUID categoryId) {
        return jpa.findIdsWithCategory(categoryId.toString());
    }

    @Override
    public List<UUID> findIdsWithTag(UUID tagId) {
        return jpa.findIdsWithTag(tagId.toString());
    }

    @Override
    public List<UUID> findIdsWithInfoItem(UUID infoItemId) {
        return jpa.findIdsWithInfoItem(infoItemId.toString());
    }

    @Override
    public List<UUID> findIdsWithReviewPoint(UUID reviewPointId) {
        return jpa.findIdsWithReviewPoint(reviewPointId.toString());
    }

    @Override
    public List<UUID> findIdsWithBookingField(UUID bookingFieldId) {
        return jpa.findIdsWithBookingField(bookingFieldId.toString());
    }

    @Override
    public List<UUID> findIdsWithTransferArea(UUID areaId) {
        return jpa.findIdsWithTransferArea(areaId.toString());
    }

    @Override
    public List<UUID> findPublishedIdsBySupplier(UUID supplierId) {
        return jpa.findIdsBySupplierAndStatus(supplierId, ExcursionStatus.PUBLISHED);
    }
}
