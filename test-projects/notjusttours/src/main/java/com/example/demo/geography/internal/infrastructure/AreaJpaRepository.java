package com.example.demo.geography.internal.infrastructure;

import com.example.demo.geography.internal.domain.area.Area;
import java.util.List;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

/** Spring Data repository for {@link Area}. Package-private — used only by the adapter. */
interface AreaJpaRepository extends JpaRepository<Area, UUID> {

    List<Area> findByCityId(UUID cityId);

    boolean existsByCityIdAndSlug(UUID cityId, String slug);
}
