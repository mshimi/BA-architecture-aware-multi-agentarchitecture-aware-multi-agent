package com.example.demo.geography.internal.infrastructure;

import com.example.demo.geography.internal.domain.location.Location;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

/** Spring Data repository for {@link Location}. Package-private — used only by the adapter. */
interface LocationJpaRepository extends JpaRepository<Location, UUID> {

    boolean existsByAreaIdAndSlug(UUID areaId, String slug);

    Optional<Location> findByGooglePlaceId(String googlePlaceId);

    boolean existsBySlug(String slug);

    java.util.List<Location> findByEnNameIgnoreCaseAndGooglePlaceIdIsNull(String enName);
}
