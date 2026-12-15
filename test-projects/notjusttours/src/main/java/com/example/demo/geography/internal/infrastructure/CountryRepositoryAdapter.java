package com.example.demo.geography.internal.infrastructure;

import com.example.demo.geography.internal.domain.country.Country;
import com.example.demo.geography.internal.domain.country.CountryRepository;
import java.util.Optional;
import java.util.UUID;
import org.springframework.stereotype.Repository;

/** Persistence adapter implementing {@link CountryRepository} over {@link CountryJpaRepository}. */
@Repository
class CountryRepositoryAdapter implements CountryRepository {

    private final CountryJpaRepository jpa;

    CountryRepositoryAdapter(CountryJpaRepository jpa) {
        this.jpa = jpa;
    }

    @Override
    public Country save(Country country) {
        return jpa.save(country);
    }

    @Override
    public Optional<Country> findById(UUID id) {
        return jpa.findById(id);
    }

    @Override
    public boolean existsBySlug(String slug) {
        return jpa.existsBySlug(slug);
    }

    @Override
    public boolean existsByIsoCode(String isoCode) {
        return jpa.existsByIsoCode(isoCode);
    }
}
