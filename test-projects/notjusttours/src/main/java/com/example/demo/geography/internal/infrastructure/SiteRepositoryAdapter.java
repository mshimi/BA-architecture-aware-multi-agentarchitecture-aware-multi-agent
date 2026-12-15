package com.example.demo.geography.internal.infrastructure;

import com.example.demo.geography.internal.domain.site.Site;
import com.example.demo.geography.internal.domain.site.SiteRepository;
import java.util.Optional;
import java.util.UUID;
import org.springframework.stereotype.Repository;

/** Persistence adapter implementing {@link SiteRepository} over {@link SiteJpaRepository}. */
@Repository
class SiteRepositoryAdapter implements SiteRepository {

    private final SiteJpaRepository jpa;

    SiteRepositoryAdapter(SiteJpaRepository jpa) {
        this.jpa = jpa;
    }

    @Override
    public Site save(Site site) {
        return jpa.save(site);
    }

    @Override
    public Optional<Site> findById(UUID id) {
        return jpa.findById(id);
    }

    @Override
    public boolean existsBySlug(String slug) {
        return jpa.existsBySlug(slug);
    }
}
