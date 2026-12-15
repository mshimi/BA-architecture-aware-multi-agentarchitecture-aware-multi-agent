package com.example.demo.currency.internal.infrastructure;

import com.example.demo.currency.internal.domain.CurrencyCatalog;
import com.example.demo.currency.internal.domain.CurrencyCatalogRepository;
import org.springframework.stereotype.Repository;

/**
 * Persistence adapter implementing the {@link CurrencyCatalogRepository} domain port by delegating to
 * the Spring Data {@link CurrencyJPARepository}. This is the only place the JPA repository is used,
 * keeping the domain free of any Spring Data coupling.
 *
 * <p>{@link #load()} reconstitutes the whole catalog from every member row; {@link #save} writes the
 * members back through {@code saveAll}, which is what makes Spring Data publish each member's
 * accumulated domain events.
 */
@Repository
class CurrencyCatalogRepositoryAdapter implements CurrencyCatalogRepository {

    private final CurrencyJPARepository jpa;

    CurrencyCatalogRepositoryAdapter(CurrencyJPARepository jpa) {
        this.jpa = jpa;
    }

    @Override
    public CurrencyCatalog load() {
        return CurrencyCatalog.reconstitute(jpa.findAll());
    }

    @Override
    public void save(CurrencyCatalog catalog) {
        jpa.saveAll(catalog.members());
    }
}