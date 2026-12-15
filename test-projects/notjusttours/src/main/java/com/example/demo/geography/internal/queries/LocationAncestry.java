package com.example.demo.geography.internal.queries;

import com.example.demo.geography.AreaView;
import com.example.demo.geography.CityView;
import com.example.demo.geography.Polygon;
import java.util.List;
import java.util.UUID;
import org.jspecify.annotations.Nullable;

/**
 * The HYBRID location→area rule (GEO REFACTOR, owner decision 2026-08-25): which area a location
 * belongs to is a fact of geometry first — the first area whose polygon contains its coordinates —
 * and only falls back to the legacy stored {@code area_id} when geometry cannot answer (no
 * coordinates, or a pin inside no drawn polygon). Adopted Google places never store an area, so for
 * them geometry is the only truth. Purely functional over the cached view lists — the lists are
 * slug-ordered, which makes the first-containing-polygon rule deterministic (sibling areas may not
 * overlap anyway, so ties need a pathological legacy state).
 */
final class LocationAncestry {

    private LocationAncestry() {
    }

    /** The containing area, else the stored-area fallback, else null. Inactive areas still resolve — hiding is the reader's rule. */
    static AreaView.@Nullable Detail area(@Nullable Double latitude, @Nullable Double longitude,
            @Nullable UUID storedAreaId, List<AreaView.Detail> areas) {
        if (latitude != null && longitude != null) {
            Polygon.Point point = new Polygon.Point(latitude, longitude);
            for (AreaView.Detail area : areas) {
                if (area.polygon() != null && area.polygon().contains(point)) {
                    return area;
                }
            }
        }
        if (storedAreaId != null) {
            for (AreaView.Detail area : areas) {
                if (area.id().equals(storedAreaId)) {
                    return area;
                }
            }
        }
        return null;
    }

    /** The containing city — the ancestry of a location whose point lies inside a city but no drawn area yet. */
    static CityView.@Nullable Detail city(@Nullable Double latitude, @Nullable Double longitude,
            List<CityView.Detail> cities) {
        if (latitude == null || longitude == null) {
            return null;
        }
        Polygon.Point point = new Polygon.Point(latitude, longitude);
        for (CityView.Detail city : cities) {
            if (city.polygon() != null && city.polygon().contains(point)) {
                return city;
            }
        }
        return null;
    }
}
