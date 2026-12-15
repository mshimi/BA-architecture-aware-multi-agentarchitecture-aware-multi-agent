package com.example.demo.admin.internal.infrastructure;

import com.example.demo.admin.internal.domain.auditlog.AuditEntry;
import com.example.demo.admin.internal.domain.auditlog.AuditEntryRepository;
import org.springframework.stereotype.Repository;

/**
 * Persistence adapter implementing {@link AuditEntryRepository} over the Spring Data
 * {@link AuditEntryJpaRepository}. Built on {@code Repository}, not {@code JpaRepository}, so no delete
 * or bulk method even exists to call — the append-only guarantee starts here.
 */
@Repository
class AuditEntryRepositoryAdapter implements AuditEntryRepository {

    private final AuditEntryJpaRepository jpa;

    AuditEntryRepositoryAdapter(AuditEntryJpaRepository jpa) {
        this.jpa = jpa;
    }

    @Override
    public AuditEntry save(AuditEntry entry) {
        return jpa.save(entry);
    }

    @Override
    public boolean existsByDedupeKey(String dedupeKey) {
        return jpa.existsByDedupeKey(dedupeKey);
    }
}
