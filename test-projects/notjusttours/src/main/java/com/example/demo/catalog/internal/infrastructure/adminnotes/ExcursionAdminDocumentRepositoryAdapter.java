package com.example.demo.catalog.internal.infrastructure.adminnotes;

import com.example.demo.catalog.internal.domain.adminnotes.ExcursionAdminDocument;
import com.example.demo.catalog.internal.domain.adminnotes.ExcursionAdminDocumentRepository;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.stereotype.Repository;

/** {@link ExcursionAdminDocumentRepository} over Spring Data JPA. */
@Repository
class ExcursionAdminDocumentRepositoryAdapter implements ExcursionAdminDocumentRepository {

    private final ExcursionAdminDocumentJpaRepository jpa;

    ExcursionAdminDocumentRepositoryAdapter(ExcursionAdminDocumentJpaRepository jpa) {
        this.jpa = jpa;
    }

    @Override
    public ExcursionAdminDocument save(ExcursionAdminDocument document) {
        return jpa.save(document);
    }

    @Override
    public Optional<ExcursionAdminDocument> findById(UUID id) {
        return jpa.findById(id);
    }

    @Override
    public void delete(ExcursionAdminDocument document) {
        jpa.delete(document);
    }

    @Override
    public List<ExcursionAdminDocument> findByExcursion(UUID excursionId) {
        return jpa.findByExcursionIdOrderByCreatedAtDescIdDesc(excursionId);
    }
}
