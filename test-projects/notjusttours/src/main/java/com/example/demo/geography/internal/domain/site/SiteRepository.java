package com.example.demo.geography.internal.domain.site;

import java.util.Optional;
import java.util.UUID;

/**
 * Domain repository (port) for the {@link Site} aggregate. Framework-agnostic; an adapter under
 * {@code internal/infrastructure} implements it over Spring Data JPA.
 */
public interface SiteRepository {

    Site save(Site site);

    Optional<Site> findById(UUID id);

    boolean existsBySlug(String slug);
}
