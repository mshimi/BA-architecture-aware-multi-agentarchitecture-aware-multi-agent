package com.example.demo.catalog.internal.application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatExceptionOfType;

import com.example.demo.catalog.internal.application.usecases.excursion.attributes.ChangeTypeUseCase;
import com.example.demo.catalog.internal.application.usecases.excursion.attributes.SetCityUseCase;
import com.example.demo.catalog.internal.application.usecases.excursion.attributes.SetGuideLanguagesUseCase;
import com.example.demo.catalog.internal.application.usecases.excursion.attributes.SetPaxRangeUseCase;
import com.example.demo.catalog.internal.application.usecases.excursion.attributes.SetZoneOverrideUseCase;
import com.example.demo.catalog.internal.domain.excursion.Excursion;
import com.example.demo.catalog.internal.domain.excursion.ExcursionException;
import com.example.demo.catalog.internal.domain.excursion.ExcursionType;
import com.example.demo.catalog.internal.domain.excursion.PaxRange;
import com.example.demo.catalog.internal.domain.excursion.SupplierInfo;
import com.example.demo.catalog.internal.domain.excursion.transfer.TransferRequirement;
import com.example.demo.catalog.internal.queries.ExcursionQueries;
import com.example.demo.geography.CityUseCase;
import com.example.demo.geography.Polygon;
import com.example.demo.geography.CountryUseCase;
import com.example.demo.language.Language;
import com.example.demo.shared.domain.Result;
import com.example.demo.shared.domain.i18n.Translated;
import com.example.demo.shared.domain.money.Currency;
import jakarta.persistence.EntityManager;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.transaction.annotation.Transactional;

/**
 * Smoke tests for the meta / constraints edit use cases: change-type, set-city (with validation), pax-range,
 * guide-languages and the time-zone override.
 */
@SpringBootTest
class ExcursionAttributeEditsIntegrationTest {

    @Autowired
    EntityManager em;

    @Autowired
    ExcursionQueries queries;

    @Autowired
    ChangeTypeUseCase changeType;

    @Autowired
    SetCityUseCase setCity;

    @Autowired
    SetPaxRangeUseCase setPaxRange;

    @Autowired
    SetGuideLanguagesUseCase setGuideLanguages;

    @Autowired
    SetZoneOverrideUseCase setZoneOverride;

    @Autowired
    CountryUseCase countryUseCase;

    @Autowired
    CityUseCase cityUseCase;

    private UUID seed() {
        Excursion excursion = Excursion.builder(
                        new Translated<>(Map.of(Language.ENGLISH, "Attribute Edits Test")),
                        ExcursionType.SHARED, TransferRequirement.OPTIONAL, SupplierInfo.of(UUID.randomUUID()),
                        Currency.EUR)
                .build();
        em.persist(excursion);
        em.flush();
        return queries.bySlug("attribute-edits-test").orElseThrow().id();
    }

    // City outlines may not overlap — each fixture city gets its own latitude band.
    private int cityCount = 0;

    private UUID city(UUID countryId, String name, boolean active) {
        double latMin = 27.0 + cityCount++;
        UUID cityId = cityUseCase.create(new CityUseCase.Create(
                countryId, new Translated<>(Map.of(Language.ENGLISH, name)), 0, "Africa/Cairo",
                Polygon.box(latMin, 33.0, latMin + 0.5, 33.9), null, "test"));
        if (active) {
            cityUseCase.changeState(new CityUseCase.ChangeState(cityId, true));
        }
        return cityId;
    }

    @Test
    @Transactional
    void changesTypePaxRangeAndGuideLanguages() {
        UUID id = seed();

        changeType.execute(new ChangeTypeUseCase.Command(id, null, ExcursionType.PRIVATE));
        setPaxRange.execute(new SetPaxRangeUseCase.Command(id, null, new PaxRange(3, 9)));
        setGuideLanguages.execute(new SetGuideLanguagesUseCase.Command(id, null, Set.of(Language.ENGLISH, Language.GERMAN)));
        em.flush();

        var row = queries.byId(id).orElseThrow();
        assertThat(row.type()).isEqualTo(ExcursionType.PRIVATE);
        assertThat(row.minPax()).isEqualTo(3);
        assertThat(row.maxPax()).isEqualTo(9);
        assertThat(row.guideLanguages()).containsExactlyInAnyOrder(Language.ENGLISH, Language.GERMAN);
    }

    /**
     * The override round-trips, clears back to "follow the city", and refuses a zone the JDK does not know.
     *
     * <p>The rejection is the half that matters: the value is stored as a plain string, so if it were not checked
     * on the way in a typo would sit there until it was resolved â€” at some customer's cancellation, months later.
     */
    @Test
    @Transactional
    void setsClearsAndValidatesTheTimeZoneOverride() {
        UUID id = seed();

        assertThat(setZoneOverride.execute(new SetZoneOverrideUseCase.Command(id, null, "Europe/Madrid")).isSuccess())
                .isTrue();
        em.flush();
        assertThat(queries.byId(id).orElseThrow().zoneId()).isEqualTo("Europe/Madrid");

        // Blank clears it: the excursion goes back to running on its city's zone, which is the normal state.
        assertThat(setZoneOverride.execute(new SetZoneOverrideUseCase.Command(id, null, "  ")).isSuccess()).isTrue();
        em.flush();
        assertThat(queries.byId(id).orElseThrow().zoneId()).isNull();

        assertThatExceptionOfType(IllegalArgumentException.class)
                .isThrownBy(() -> setZoneOverride.execute(
                        new SetZoneOverrideUseCase.Command(id, null, "Europe/Atlantis")))
                .withMessageContaining("Europe/Atlantis");
    }

    @Test
    @Transactional
    void setsAnActiveCityButRejectsAnInactiveOne() {
        UUID id = seed();
        UUID countryId = countryUseCase.create(new CountryUseCase.Create(
                "EG", new Translated<>(Map.of(Language.ENGLISH, "Egypt")), null, "test"));

        UUID active = city(countryId, "Hurghada", true);
        assertThat(setCity.execute(new SetCityUseCase.Command(id, null, active)).isSuccess()).isTrue();
        em.flush();
        assertThat(queries.byId(id).orElseThrow().cityId()).isEqualTo(active);

        UUID inactive = city(countryId, "Sahl Hasheesh", false);
        Result<Void, ExcursionException> rejected = setCity.execute(new SetCityUseCase.Command(id, null, inactive));
        assertThat(((Result.Failure<Void, ExcursionException>) rejected).error())
                .isInstanceOf(ExcursionException.InvalidReference.class);
    }
}
