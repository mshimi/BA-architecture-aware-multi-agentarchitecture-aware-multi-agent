package com.example.demo.geography.internal.infrastructure;

import com.example.demo.geography.internal.domain.country.Country;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

/** Spring Data repository for {@link Country}. Package-private — used only by the adapter. */
interface CountryJpaRepository extends JpaRepository<Country, UUID> {

    boolean existsBySlug(String slug);

    boolean existsByIsoCode(String isoCode);
}
