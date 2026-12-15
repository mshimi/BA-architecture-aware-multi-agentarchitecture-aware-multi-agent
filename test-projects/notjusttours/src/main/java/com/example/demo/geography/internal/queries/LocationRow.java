package com.example.demo.geography.internal.queries;

import com.example.demo.geography.LocationType;
import com.example.demo.shared.domain.i18n.Translated;
import java.util.UUID;
import org.jspecify.annotations.Nullable;

/**
 * Flat read projection of one location — GEO REFACTOR: the ancestry is no longer JOINed in the
 * query (the old inner join both hid rows with a broken stored area and made dynamic resolution
 * impossible); {@link GeographyDetailCache} composes the {@code LocationView.Detail} from this row
 * plus {@link LocationAncestry} over the cached area/city polygons.
 */
record LocationRow(
        UUID id,
        @Nullable UUID areaId,
        String slug,
        boolean active,
        LocationType type,
        Translated<String> name,
        String enName,
        @Nullable Double latitude,
        @Nullable Double longitude,
        @Nullable String address,
        @Nullable String phone) {
}
