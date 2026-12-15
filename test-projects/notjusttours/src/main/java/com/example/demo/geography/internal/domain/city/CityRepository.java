package com.example.demo.geography.internal.domain.city;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

/** Domain repository (port) for the {@link City} aggregate. */
public interface CityRepository {

    City save(City city);

    Optional<City> findById(UUID id);

    /** All cities — the polygon-overlap guard scans every drawn outline (the table is small). */
    List<City> findAll();

    boolean existsBySlug(String slug);
}
