package com.example.demo.fulfilment.internal.domain.service;

import com.example.demo.shared.domain.i18n.Translated;
import java.util.UUID;

/**
 * A place a customer is collected from or delivered to — frozen as it read when the service was sold. A hotel
 * can be renamed or closed; a booking a year old still has to print a meaningful pickup point.
 *
 * <p>A record because it is stored as JSONB.
 */
public record Place(

        /** The place it was copied from, kept for tracing. */
        UUID locationId,

        /** Its name as it read when sold, per language. */
        Translated<String> name,

        /** What sort of place it is. */
        LocationType type,

        /** The area it sits in — what priced a drive to or from it; rates are set between areas, not hotels. */
        UUID areaId) {

    public static Place of(UUID locationId, Translated<String> name, LocationType type, UUID areaId) {
        return new Place(locationId, name, type, areaId);
    }
}
