package com.example.demo.geography.internal.external;

import com.example.demo.geography.LocationType;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Maps Google Places {@code types[]} onto our {@link LocationType}. Google tags a place with many
 * types at once; the FIRST specific match wins (specific before generic — a "resort_hotel" is also
 * "lodging", and must land on HOTEL, not the lodging fallback). A place with lodging-ish types but
 * no specific hit becomes a HOTEL; anything else unmatched becomes an ATTRACTION — a visible,
 * honest bucket rather than a wrong guess.
 */
final class GooglePlaceTypes {

    /** Specific Google type → our type; checked in declaration order via the type list scan. */
    private static final Map<String, LocationType> SPECIFIC = Map.ofEntries(
            Map.entry("hotel", LocationType.HOTEL),
            Map.entry("resort_hotel", LocationType.HOTEL),
            Map.entry("motel", LocationType.HOTEL),
            Map.entry("extended_stay_hotel", LocationType.HOTEL),
            Map.entry("apartment_or_condo", LocationType.APARTMENT),
            Map.entry("apartment_complex", LocationType.APARTMENT),
            Map.entry("apartment_building", LocationType.APARTMENT),
            Map.entry("guest_house", LocationType.GUEST_HOUSE),
            Map.entry("bed_and_breakfast", LocationType.GUEST_HOUSE),
            Map.entry("inn", LocationType.GUEST_HOUSE),
            Map.entry("hostel", LocationType.HOSTEL),
            Map.entry("restaurant", LocationType.RESTAURANT),
            Map.entry("cafe", LocationType.RESTAURANT),
            Map.entry("airport", LocationType.AIRPORT),
            Map.entry("international_airport", LocationType.AIRPORT),
            Map.entry("airstrip", LocationType.AIRPORT),
            Map.entry("marina", LocationType.MARINA),
            Map.entry("ferry_terminal", LocationType.PORT),
            Map.entry("seaport", LocationType.PORT),
            Map.entry("shopping_mall", LocationType.MALL),
            Map.entry("tourist_attraction", LocationType.ATTRACTION));

    /** Generic lodging markers — no specific hit but one of these present ⇒ HOTEL. */
    private static final Set<String> LODGING = Set.of("lodging", "campground", "camping_cabin",
            "cottage", "farmstay", "private_guest_room");

    private GooglePlaceTypes() {
    }

    static LocationType toLocationType(List<String> googleTypes) {
        if (googleTypes == null || googleTypes.isEmpty()) {
            return LocationType.HOTEL; // the lookup is hotel-first; an untyped place is most likely one
        }
        for (String type : googleTypes) {
            LocationType mapped = SPECIFIC.get(type);
            if (mapped != null) {
                return mapped;
            }
        }
        return googleTypes.stream().anyMatch(LODGING::contains) ? LocationType.HOTEL : LocationType.ATTRACTION;
    }
}
