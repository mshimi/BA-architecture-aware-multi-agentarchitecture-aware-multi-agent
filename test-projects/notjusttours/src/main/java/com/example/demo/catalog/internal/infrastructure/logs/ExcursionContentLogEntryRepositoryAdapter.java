package com.example.demo.catalog.internal.infrastructure.logs;

import com.example.demo.catalog.internal.domain.logs.content.ExcursionContentLogEntry;
import com.example.demo.catalog.internal.domain.logs.content.ExcursionContentLogEntryRepository;
import org.springframework.stereotype.Repository;

/**
 * Persistence adapter implementing {@link ExcursionContentLogEntryRepository} over
 * {@link ExcursionContentLogEntryJpaRepository}.
 */
@Repository
class ExcursionContentLogEntryRepositoryAdapter implements ExcursionContentLogEntryRepository {

    private final ExcursionContentLogEntryJpaRepository jpa;

    ExcursionContentLogEntryRepositoryAdapter(ExcursionContentLogEntryJpaRepository jpa) {
        this.jpa = jpa;
    }

    @Override
    public ExcursionContentLogEntry save(ExcursionContentLogEntry entry) {
        return jpa.save(entry);
    }
}
