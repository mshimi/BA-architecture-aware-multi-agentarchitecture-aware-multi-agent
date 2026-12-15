package com.example.demo.catalog.internal.domain.adminnotes;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

/**
 * Domain repository (port) for {@link ExcursionAdminNote}. Implemented by an adapter under
 * {@code internal/infrastructure} over Spring Data JPA.
 */
public interface ExcursionAdminNoteRepository {

    ExcursionAdminNote save(ExcursionAdminNote note);

    Optional<ExcursionAdminNote> findById(UUID id);

    void delete(ExcursionAdminNote note);

    /** The excursion's thread, oldest first (a conversation reads downward). */
    List<ExcursionAdminNote> findByExcursion(UUID excursionId);
}
