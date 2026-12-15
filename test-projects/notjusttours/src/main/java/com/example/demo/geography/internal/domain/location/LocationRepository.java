package com.example.demo.geography.internal.domain.location;

import java.util.Optional;
import java.util.UUID;

/** Domain repository (port) for the {@link Location} aggregate. */
public interface LocationRepository {

    Location save(Location location);

    Optional<Location> findById(UUID id);

    /** Location slugs are unique within their area. */
    boolean existsByAreaIdAndSlug(UUID areaId, String slug);

    /** The adoption dedupe: the same Google place resolves to the same location forever. */
    Optional<Location> findByGooglePlaceId(String googlePlaceId);

    /** Global slug check — adopted places have no area, so their slugs dedupe app-wide. */
    boolean existsBySlug(String slug);

    /** Hand-made rows the adoption path may converge onto (same name, no Google identity yet). */
    java.util.List<Location> findByEnNameIgnoreCaseAndGooglePlaceIdIsNull(String enName);
}
