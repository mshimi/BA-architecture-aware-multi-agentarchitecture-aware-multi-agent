package com.example.demo.cart.internal.external;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.example.demo.geography.CityView;
import com.example.demo.geography.CountryView;
import com.example.demo.geography.GeographyQueries;
import com.example.demo.geography.LocationType;
import com.example.demo.geography.LocationView;
import com.example.demo.language.Language;
import com.example.demo.shared.domain.i18n.Translated;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.Test;

/**
 * Pure mapping tests for {@link GeographyGateway}: geography's view records → booking-owned {@code PickupInfo} /
 * {@code CityInfo}, with the collaborator {@link GeographyQueries} mocked (no Spring context).
 */
class GeographyGatewayTest {

    private final GeographyQueries geography = mock(GeographyQueries.class);
    private final GeographyGateway gateway = new GeographyGateway(geography);

    private static Translated<String> t(String english) {
        return new Translated<>(Map.of(Language.ENGLISH, english));
    }

    @Test
    void cityMapsNameAndCountryName() {
        UUID cityId = UUID.randomUUID();
        Translated<String> cityName = t("Dubai");
        Translated<String> countryName = t("United Arab Emirates");
        CountryView.Summary country = new CountryView.Summary(UUID.randomUUID(), "AE", "uae", countryName);
        when(geography.city(cityId)).thenReturn(Optional.of(
                new CityView.Detail(cityId, "dubai", true, 0, null, cityName, country, "Africa/Cairo", null)));

        Optional<GeographyGateway.CityInfo> info = gateway.city(cityId);

        assertThat(info).contains(new GeographyGateway.CityInfo(cityName, countryName));
    }

    @Test
    void cityWithoutCountryMapsNullCountryName() {
        UUID cityId = UUID.randomUUID();
        Translated<String> cityName = t("Orphan City");
        when(geography.city(cityId)).thenReturn(Optional.of(
                new CityView.Detail(cityId, "orphan", true, 0, null, cityName, null, "Africa/Cairo", null)));

        assertThat(gateway.city(cityId)).contains(new GeographyGateway.CityInfo(cityName, null));
    }

    @Test
    void unknownCityIsEmpty() {
        UUID cityId = UUID.randomUUID();
        when(geography.city(cityId)).thenReturn(Optional.empty());

        assertThat(gateway.city(cityId)).isEmpty();
    }

    @Test
    void pickupMapsIdSlugNameAreaAndType() {
        UUID locationId = UUID.randomUUID();
        UUID areaId = UUID.randomUUID();
        Translated<String> name = t("Atlantis The Palm");
        when(geography.locationSummary(locationId)).thenReturn(Optional.of(
                new LocationView.Summary(locationId, areaId, "atlantis", LocationType.HOTEL, name, "Atlantis")));

        Optional<GeographyGateway.PickupInfo> info = gateway.pickup(locationId);

        assertThat(info).contains(
                new GeographyGateway.PickupInfo(locationId, "atlantis", name, areaId, LocationType.HOTEL));
    }

    @Test
    void unknownPickupIsEmpty() {
        UUID locationId = UUID.randomUUID();
        when(geography.locationSummary(locationId)).thenReturn(Optional.empty());

        assertThat(gateway.pickup(locationId)).isEmpty();
    }
}
