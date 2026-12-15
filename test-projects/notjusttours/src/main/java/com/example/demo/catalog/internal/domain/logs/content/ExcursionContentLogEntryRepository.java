package com.example.demo.catalog.internal.domain.logs.content;

/**
 * Domain repository (port) for the {@link ExcursionContentLogEntry} content history. Append-only — entries are
 * only ever added. Implemented by an adapter under {@code internal/infrastructure} over Spring Data JPA.
 */
public interface ExcursionContentLogEntryRepository {

    ExcursionContentLogEntry save(ExcursionContentLogEntry entry);
}
