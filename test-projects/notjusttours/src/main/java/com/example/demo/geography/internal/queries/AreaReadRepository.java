package com.example.demo.geography.internal.queries;

import com.example.demo.geography.AreaView;
import com.example.demo.geography.internal.domain.area.Area;
import java.util.List;
import java.util.UUID;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.Repository;

/**
 * Read-only projection of {@link Area} into {@link AreaView.Detail} (CQRS read side). Loads the full
 * slug-ordered list (joining the parent city + country and nesting their summaries); all / active / by-city /
 * by-id / search / stats are derived in memory (cached via {@code GeographyDetailCache}).
 */
interface AreaReadRepository extends Repository<Area, UUID> {

    /** Detail joins the parent city and country (by raw ids) and nests their summaries. */
    String DETAIL = "select new com.example.demo.geography.AreaView$Detail("
            + "a.id, a.slug, a.active, a.sortOrder, a.name, "
            + "new com.example.demo.geography.CityView$Summary(ci.id, ci.countryId, ci.slug, ci.sortOrder, ci.name, ci.zoneId), "
            + "new com.example.demo.geography.CountryView$Summary(co.id, co.isoCode, co.slug, co.name), "
            + "a.polygon) "
            + "from Area a, com.example.demo.geography.internal.domain.city.City ci, "
            + "com.example.demo.geography.internal.domain.country.Country co "
            + "where ci.id = a.cityId and co.id = ci.countryId ";

    @Query(DETAIL + "order by a.slug")
    List<AreaView.Detail> findAllDetails();
}
