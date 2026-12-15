package com.example.demo.geography.internal.infrastructure;

import com.example.demo.geography.internal.domain.city.City;
import com.example.demo.geography.internal.domain.city.CityRepository;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.stereotype.Repository;

/** Persistence adapter implementing {@link CityRepository} over {@link CityJpaRepository}. */
@Repository
class CityRepositoryAdapter implements CityRepository {

    private final CityJpaRepository jpa;

    CityRepositoryAdapter(CityJpaRepository jpa) {
        this.jpa = jpa;
    }

    @Override
    public City save(City city) {
        return jpa.save(city);
    }

    @Override
    public Optional<City> findById(UUID id) {
        return jpa.findById(id);
    }

    @Override
    public List<City> findAll() {
        return jpa.findAll();
    }

    @Override
    public boolean existsBySlug(String slug) {
        return jpa.existsBySlug(slug);
    }
}
