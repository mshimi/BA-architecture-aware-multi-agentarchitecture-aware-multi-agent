package com.example.demo.geography.internal.queries;

import com.example.demo.geography.CityView;
import com.example.demo.geography.internal.domain.city.City;
import java.util.List;
import java.util.UUID;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.Repository;

/**
 * Read-only projection of {@link City} into {@link CityView.Detail} (CQRS read side). Loads the full
 * slug-ordered list (joining the parent country and nesting its summary); all / active / by-country / by-id /
 * search / stats are derived in memory (cached via {@code GeographyDetailCache}).
 */
interface CityReadRepository extends Repository<City, UUID> {

    /** Detail joins the parent country (by raw id) and nests its summary. */
    String DETAIL = "select new com.example.demo.geography.CityView$Detail("
            + "c.id, c.slug, c.active, c.sortOrder, c.coverImageId, c.name, "
            + "new com.example.demo.geography.CountryView$Summary(co.id, co.isoCode, co.slug, co.name), "
            + "c.zoneId, c.polygon) "
            + "from City c, com.example.demo.geography.internal.domain.country.Country co "
            + "where co.id = c.countryId ";

    @Query(DETAIL + "order by c.slug")
    List<CityView.Detail> findAllDetails();
}
