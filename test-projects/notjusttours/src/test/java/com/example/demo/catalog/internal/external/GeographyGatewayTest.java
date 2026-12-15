package com.example.demo.catalog.internal.external;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.example.demo.geography.AreaView;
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
 * Pure mapping tests for {@link GeographyGateway}: geography's view records → catalog-owned
 * {@code AreaInfo}/{@code CityInfo}/{@code CityDetailInfo}, plus the {@code active()} re-checks and the location →
 * area hop. {@link GeographyQueries} is mocked (no Spring context).
 */
class GeographyGatewayTest {

    private final GeographyQueries geography = mock(GeographyQueries.class);
    private final GeographyGateway gateway = new GeographyGateway(geography);

    private static Translated<String> t(String english) {
        return new Translated<>(Map.of(Language.ENGLISH, english));
    }

    @Test
    void areaOfLocationReturnsTheParentAreaId() {
        UUID locationId = UUID.randomUUID();
        UUID areaId = UUID.randomUUID();
        when(geography.locationSummary(locationId)).thenReturn(Optional.of(
                new LocationView.Summary(locationId, areaId, "atlantis", LocationType.HOTEL, t("Atlantis"), "Atlantis")));

        assertThat(gateway.areaOfLocation(locationId)).contains(areaId);
    }

    @Test
    void areaSummaryMapsIdentityAndPlainName() {
        UUID areaId = UUID.randomUUID();
        UUID cityId = UUID.randomUUID();
        when(geography.areaSummary(areaId)).thenReturn(Optional.of(
                new AreaView.Summary(areaId, cityId, "sekala", 0, "Sekala")));

        assertThat(gateway.areaSummary(areaId))
                .contains(new GeographyGateway.AreaInfo(areaId, cityId, "sekala", "Sekala"));
    }

    @Test
    void citySummaryMapsIdentityAndTranslatedName() {
        UUID cityId = UUID.randomUUID();
        UUID countryId = UUID.randomUUID();
        Translated<String> name = t("Dubai");
        when(geography.citySummary(cityId)).thenReturn(Optional.of(
                new CityView.Summary(cityId, countryId, "dubai", 0, name, "Africa/Cairo")));

        assertThat(gateway.citySummary(cityId))
                .contains(new GeographyGateway.CityInfo(cityId, countryId, "dubai", name, "Africa/Cairo"));
    }

    @Test
    void cityDetailMapsCountryIdAndName() {
        UUID cityId = UUID.randomUUID();
        UUID countryId = UUID.randomUUID();
        UUID cover = UUID.randomUUID();
        Translated<String> name = t("Dubai");
        Translated<String> countryName = t("United Arab Emirates");
        CountryView.Summary country = new CountryView.Summary(countryId, "AE", "uae", countryName);
        when(geography.city(cityId)).thenReturn(Optional.of(
                new CityView.Detail(cityId, "dubai", true, 0, cover, name, country, "Africa/Cairo", null)));

        assertThat(gateway.city(cityId)).contains(new GeographyGateway.CityDetailInfo(
                cityId, "dubai", name, true, cover, countryId, countryName, "AE"));
    }

    @Test
    void cityDetailWithoutCountryMapsNulls() {
        UUID cityId = UUID.randomUUID();
        Translated<String> name = t("Orphan City");
        when(geography.city(cityId)).thenReturn(Optional.of(
                new CityView.Detail(cityId, "orphan", true, 0, null, name, null, "Africa/Cairo", null)));

        assertThat(gateway.city(cityId)).contains(new GeographyGateway.CityDetailInfo(
                cityId, "orphan", name, true, null, null, null));
    }

    @Test
    void activeChecksReadTheActiveFlag() {
        UUID cityId = UUID.randomUUID();
        UUID areaId = UUID.randomUUID();
        when(geography.city(cityId)).thenReturn(Optional.of(
                new CityView.Detail(cityId, "dubai", false, 0, null, t("Dubai"), null, "Africa/Cairo", null)));
        when(geography.area(areaId)).thenReturn(Optional.of(
                new AreaView.Detail(areaId, "sekala", true, 0, "Sekala", null, null, null)));

        assertThat(gateway.cityActive(cityId)).contains(false);
        assertThat(gateway.areaActive(areaId)).contains(true);
    }
}
