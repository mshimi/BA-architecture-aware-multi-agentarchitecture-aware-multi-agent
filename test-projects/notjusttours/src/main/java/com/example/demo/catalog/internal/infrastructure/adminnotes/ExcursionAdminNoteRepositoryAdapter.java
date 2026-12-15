package com.example.demo.catalog.internal.infrastructure.adminnotes;

import com.example.demo.catalog.internal.domain.adminnotes.ExcursionAdminNote;
import com.example.demo.catalog.internal.domain.adminnotes.ExcursionAdminNoteRepository;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.stereotype.Repository;

/** {@link ExcursionAdminNoteRepository} over Spring Data JPA. */
@Repository
class ExcursionAdminNoteRepositoryAdapter implements ExcursionAdminNoteRepository {

    private final ExcursionAdminNoteJpaRepository jpa;

    ExcursionAdminNoteRepositoryAdapter(ExcursionAdminNoteJpaRepository jpa) {
        this.jpa = jpa;
    }

    @Override
    public ExcursionAdminNote save(ExcursionAdminNote note) {
        return jpa.save(note);
    }

    @Override
    public Optional<ExcursionAdminNote> findById(UUID id) {
        return jpa.findById(id);
    }

    @Override
    public void delete(ExcursionAdminNote note) {
        jpa.delete(note);
    }

    @Override
    public List<ExcursionAdminNote> findByExcursion(UUID excursionId) {
        return jpa.findByExcursionIdOrderByCreatedAtAscIdAsc(excursionId);
    }
}
