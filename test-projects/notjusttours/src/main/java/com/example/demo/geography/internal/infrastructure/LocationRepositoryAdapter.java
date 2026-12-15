package com.example.demo.geography.internal.infrastructure;

import com.example.demo.geography.internal.domain.location.Location;
import com.example.demo.geography.internal.domain.location.LocationRepository;
import java.util.Optional;
import java.util.UUID;
import org.springframework.stereotype.Repository;

/** Persistence adapter implementing {@link LocationRepository} over {@link LocationJpaRepository}. */
@Repository
class LocationRepositoryAdapter implements LocationRepository {

    private final LocationJpaRepository jpa;

    LocationRepositoryAdapter(LocationJpaRepository jpa) {
        this.jpa = jpa;
    }

    @Override
    public Location save(Location location) {
        return jpa.save(location);
    }

    @Override
    public Optional<Location> findById(UUID id) {
        return jpa.findById(id);
    }

    @Override
    public boolean existsByAreaIdAndSlug(UUID areaId, String slug) {
        return jpa.existsByAreaIdAndSlug(areaId, slug);
    }

    @Override
    public Optional<Location> findByGooglePlaceId(String googlePlaceId) {
        return jpa.findByGooglePlaceId(googlePlaceId);
    }

    @Override
    public boolean existsBySlug(String slug) {
        return jpa.existsBySlug(slug);
    }

    @Override
    public java.util.List<Location> findByEnNameIgnoreCaseAndGooglePlaceIdIsNull(String enName) {
        return jpa.findByEnNameIgnoreCaseAndGooglePlaceIdIsNull(enName);
    }
}
