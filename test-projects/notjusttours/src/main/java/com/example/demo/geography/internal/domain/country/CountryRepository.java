package com.example.demo.geography.internal.domain.country;

import java.util.Optional;
import java.util.UUID;

/**
 * Domain repository (port) for the {@link Country} aggregate. Framework-agnostic; an adapter under
 * {@code internal/infrastructure} implements it over Spring Data JPA.
 */
public interface CountryRepository {

    Country save(Country country);

    Optional<Country> findById(UUID id);

    boolean existsBySlug(String slug);

    boolean existsByIsoCode(String isoCode);
}
