package com.example.demo.geography.internal.infrastructure;

import com.example.demo.geography.internal.domain.city.City;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

/** Spring Data repository for {@link City}. Package-private — used only by the adapter. */
interface CityJpaRepository extends JpaRepository<City, UUID> {

    boolean existsBySlug(String slug);
}
