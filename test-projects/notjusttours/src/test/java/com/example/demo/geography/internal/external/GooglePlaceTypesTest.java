package com.example.demo.geography.internal.external;

import static org.assertj.core.api.Assertions.assertThat;

import com.example.demo.geography.LocationType;
import java.util.List;
import org.junit.jupiter.api.Test;

/** Unit tests for the Google {@code types[]} → {@link LocationType} mapping. */
class GooglePlaceTypesTest {

    @Test
    void specificTypesWinOverGenericLodging() {
        assertThat(GooglePlaceTypes.toLocationType(List.of("lodging", "resort_hotel", "point_of_interest")))
                .isEqualTo(LocationType.HOTEL);
        assertThat(GooglePlaceTypes.toLocationType(List.of("lodging", "hostel")))
                .isEqualTo(LocationType.HOSTEL);
        assertThat(GooglePlaceTypes.toLocationType(List.of("lodging", "guest_house")))
                .isEqualTo(LocationType.GUEST_HOUSE);
        assertThat(GooglePlaceTypes.toLocationType(List.of("apartment_complex", "lodging")))
                .isEqualTo(LocationType.APARTMENT);
    }

    @Test
    void nonLodgingKindsMapToTheirOwnTypes() {
        assertThat(GooglePlaceTypes.toLocationType(List.of("international_airport", "airport")))
                .isEqualTo(LocationType.AIRPORT);
        assertThat(GooglePlaceTypes.toLocationType(List.of("restaurant", "food")))
                .isEqualTo(LocationType.RESTAURANT);
        assertThat(GooglePlaceTypes.toLocationType(List.of("marina"))).isEqualTo(LocationType.MARINA);
        assertThat(GooglePlaceTypes.toLocationType(List.of("shopping_mall"))).isEqualTo(LocationType.MALL);
        assertThat(GooglePlaceTypes.toLocationType(List.of("ferry_terminal"))).isEqualTo(LocationType.PORT);
    }

    @Test
    void genericLodgingBecomesHotelAndUnknownBecomesAttraction() {
        assertThat(GooglePlaceTypes.toLocationType(List.of("lodging", "point_of_interest")))
                .isEqualTo(LocationType.HOTEL);
        assertThat(GooglePlaceTypes.toLocationType(List.of("art_gallery", "museum")))
                .isEqualTo(LocationType.ATTRACTION);
        // hotel-first lookup: an untyped place is most likely the hotel the traveller typed
        assertThat(GooglePlaceTypes.toLocationType(List.of())).isEqualTo(LocationType.HOTEL);
        assertThat(GooglePlaceTypes.toLocationType(null)).isEqualTo(LocationType.HOTEL);
    }
}
