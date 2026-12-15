package com.example.demo.geography.internal.queries;

import com.example.demo.geography.internal.domain.location.Location;
import java.util.List;
import java.util.UUID;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.Repository;

/**
 * Read-only flat projection of {@link Location} (CQRS read side). GEO REFACTOR: the old constructor
 * projection inner-joined area → city → country via the stored {@code areaId} — that both hid every
 * row whose stored ancestry was broken AND contradicted the hybrid rule where the area is resolved
 * from coordinates. The rows come out flat; {@code GeographyDetailCache} composes the
 * {@code LocationView.Detail}s with {@link LocationAncestry}.
 */
interface LocationReadRepository extends Repository<Location, UUID> {

    String ROW = "select new com.example.demo.geography.internal.queries.LocationRow("
            + "l.id, l.areaId, l.slug, l.active, l.type, l.name, l.enName, "
            + "l.latitude, l.longitude, l.address, l.phone) "
            + "from Location l ";

    @Query(ROW + "order by l.slug")
    List<LocationRow> findAllRows();
}
