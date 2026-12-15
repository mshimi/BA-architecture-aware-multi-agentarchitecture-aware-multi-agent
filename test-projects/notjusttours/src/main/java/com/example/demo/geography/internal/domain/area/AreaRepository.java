package com.example.demo.geography.internal.domain.area;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

/** Domain repository (port) for the {@link Area} aggregate. */
public interface AreaRepository {

    Area save(Area area);

    Optional<Area> findById(UUID id);

    /** All areas of a city — the city-polygon redraw checks each stays inside the new outline. */
    List<Area> findByCityId(UUID cityId);

    /** Areas slugs are unique within their city. */
    boolean existsByCityIdAndSlug(UUID cityId, String slug);
}
