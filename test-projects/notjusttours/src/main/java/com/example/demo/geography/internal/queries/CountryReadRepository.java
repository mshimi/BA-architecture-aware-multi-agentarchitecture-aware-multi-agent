package com.example.demo.geography.internal.queries;

import com.example.demo.geography.CountryView;
import com.example.demo.geography.internal.domain.country.Country;
import java.util.List;
import java.util.UUID;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.Repository;

/**
 * Read-only projection of {@link Country} into {@link CountryView.Detail} (CQRS read side). Loads the full
 * slug-ordered list; all / active / by-id / by-slug / stats are derived in memory (cached via
 * {@code GeographyDetailCache}). The converted {@code name} projects into the view as a {@code Translated} value.
 */
interface CountryReadRepository extends Repository<Country, UUID> {

    String DETAIL = "select new com.example.demo.geography.CountryView$Detail("
            + "c.id, c.isoCode, c.slug, c.active, c.coverImageId, c.name) from Country c ";

    @Query(DETAIL + "order by c.slug")
    List<CountryView.Detail> findAllDetails();
}
