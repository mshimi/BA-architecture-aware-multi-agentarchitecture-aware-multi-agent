package com.example.demo.geography.internal.infrastructure;

import com.example.demo.geography.internal.domain.area.Area;
import com.example.demo.geography.internal.domain.area.AreaRepository;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.stereotype.Repository;

/** Persistence adapter implementing {@link AreaRepository} over {@link AreaJpaRepository}. */
@Repository
class AreaRepositoryAdapter implements AreaRepository {

    private final AreaJpaRepository jpa;

    AreaRepositoryAdapter(AreaJpaRepository jpa) {
        this.jpa = jpa;
    }

    @Override
    public Area save(Area area) {
        return jpa.save(area);
    }

    @Override
    public Optional<Area> findById(UUID id) {
        return jpa.findById(id);
    }

    @Override
    public List<Area> findByCityId(UUID cityId) {
        return jpa.findByCityId(cityId);
    }

    @Override
    public boolean existsByCityIdAndSlug(UUID cityId, String slug) {
        return jpa.existsByCityIdAndSlug(cityId, slug);
    }
}
