package com.example.demo.catalog.internal.domain.adminnotes;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

/**
 * Domain repository (port) for {@link ExcursionAdminDocument}. Implemented by an adapter under
 * {@code internal/infrastructure} over Spring Data JPA.
 */
public interface ExcursionAdminDocumentRepository {

    ExcursionAdminDocument save(ExcursionAdminDocument document);

    Optional<ExcursionAdminDocument> findById(UUID id);

    void delete(ExcursionAdminDocument document);

    /** The excursion's library, newest first (the latest price list is the one that matters). */
    List<ExcursionAdminDocument> findByExcursion(UUID excursionId);
}
