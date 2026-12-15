package com.example.demo.geography;

import com.example.demo.media.TestImages;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.example.demo.language.Language;
import com.example.demo.media.MediaEvent;
import com.example.demo.shared.domain.i18n.Translated;
import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.util.Map;
import java.util.UUID;
import javax.imageio.ImageIO;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.modulith.test.ApplicationModuleTest;
import org.springframework.modulith.test.ApplicationModuleTest.BootstrapMode;
import org.springframework.modulith.test.AssertablePublishedEvents;
import org.springframework.transaction.annotation.Transactional;

/**
 * Integration tests for the {@code geography} module: drives the real use-case handlers and the single
 * {@link GeographyQueries} reader, asserting persistence, the per-aggregate events, the translated-name
 * JSON round-trip, the uniqueness/parent guards, the active filter, and the media flow (cover image is
 * uploaded by the use case and deleted via a media event).
 *
 * <p>Bootstrapped with dependencies so the {@code media} module (the cover-image upload) wires up.
 */
@ApplicationModuleTest(BootstrapMode.ALL_DEPENDENCIES)
@Transactional
class GeographyModuleIntegrationTest {

    /** A real 16Ã—16 PNG the media rendition pipeline can decode. */
    private static final byte[] PNG = TestImages.PNG;


    @Autowired CountryUseCase countries;
    @Autowired CityUseCase cities;
    @Autowired AreaUseCase areas;
    @Autowired LocationUseCase locations;
    @Autowired GeographyQueries queries;

    @PersistenceContext EntityManager em;

    private static Translated<String> name(String english, String german) {
        return new Translated<>(Map.of(Language.ENGLISH, english, Language.GERMAN, german));
    }

    @Test
    void createCountryPublishesEventAndIsQueryableWithTranslatedName(AssertablePublishedEvents events) {
        UUID id = countries.create(new CountryUseCase.Create("DE", name("Germany", "Deutschland"), null, "seed"));

        assertThat(events).contains(GeographyEvent.CountryStateChanged.class)
                .matching(event -> event.countryId().equals(id));

        CountryView.Detail view = queries.country(id).orElseThrow();
        assertThat(view.isoCode()).isEqualTo("DE");
        assertThat(view.slug()).isEqualTo("germany");        // derived from the English name
        assertThat(view.active()).isFalse();
        assertThat(view.coverImageId()).isNull();
        assertThat(view.name(Language.GERMAN)).isEqualTo("Deutschland"); // JSON converter round-trip
        assertThat(view.name(Language.ENGLISH)).isEqualTo("Germany");
    }

    @Test
    void duplicateSlugAndIsoCodeAreRejected() {
        countries.create(new CountryUseCase.Create("FR", name("France", "Frankreich"), null, "seed"));

        assertThatThrownBy(() -> countries.create(new CountryUseCase.Create("FX", name("France", "X"), null, "seed")))
                .isInstanceOf(GeographyException.SlugAlreadyExists.class);
        assertThatThrownBy(() -> countries.create(new CountryUseCase.Create("FR", name("Gaul", "Gallien"), null, "seed")))
                .isInstanceOf(GeographyException.IsoCodeAlreadyExists.class);
    }

    @Test
    void buildsTheHierarchyAndReadsChildrenByParent() {
        UUID countryId = countries.create(new CountryUseCase.Create("ES", name("Spain", "Spanien"), null, "seed"));
        UUID cityId = cities.create(new CityUseCase.Create(countryId, name("Madrid", "Madrid"), 1, "Africa/Cairo",
                Polygon.box(40.0, -4.0, 40.8, -3.3), null, "seed"));
        UUID areaId = areas.create(new AreaUseCase.Create(cityId, "Centro", 1,
                Polygon.box(40.3, -3.8, 40.5, -3.6), "seed"));
        UUID locationId = locations.create(
                new LocationUseCase.Create(areaId, name("Grand Hotel", "Grandhotel"), LocationType.HOTEL,
                        null, null, null, null, "seed"));

        assertThat(queries.citiesByCountry(countryId)).extracting(CityView::id).contains(cityId);
        assertThat(queries.areasByCity(cityId)).extracting(AreaView::id).contains(areaId);
        assertThat(queries.locationsByArea(areaId)).extracting(LocationView::id).contains(locationId);
        assertThat(queries.area(areaId)).get().extracting(AreaView::name).isEqualTo("Centro");
        assertThat(queries.location(locationId)).get().extracting(LocationView::type).isEqualTo(LocationType.HOTEL);

        // Detail views carry the full parent ancestry as summaries.
        CityView.Detail cityDetail = queries.city(cityId).orElseThrow();
        assertThat(cityDetail.country().slug()).isEqualTo("spain");

        AreaView.Detail areaDetail = queries.area(areaId).orElseThrow();
        assertThat(areaDetail.city().slug()).isEqualTo("madrid");
        assertThat(areaDetail.country().slug()).isEqualTo("spain");

        LocationView.Detail locationDetail = queries.location(locationId).orElseThrow();
        assertThat(locationDetail.area().slug()).isEqualTo("centro");
        assertThat(locationDetail.city().slug()).isEqualTo("madrid");
        assertThat(locationDetail.country().slug()).isEqualTo("spain");
    }

    @Test
    void anAreaOutsideTheCityPolygonIsRejected() {
        UUID countryId = countries.create(new CountryUseCase.Create("PT", name("Portugal", "Portugal"), null, "seed"));
        UUID cityId = cities.create(new CityUseCase.Create(countryId, name("Lisbon", "Lissabon"), 0, "Africa/Cairo",
                Polygon.box(38.6, -9.3, 38.8, -9.0), null, "seed"));

        // wholly elsewhere — refused by name
        assertThatThrownBy(() -> areas.create(new AreaUseCase.Create(cityId, "Elsewhere", 0,
                Polygon.box(40.0, -4.0, 40.5, -3.5), "seed")))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("outside the city polygon");

        // half in, half out is out too — every vertex must land inside
        assertThatThrownBy(() -> areas.create(new AreaUseCase.Create(cityId, "Halfway", 0,
                Polygon.box(38.7, -9.2, 39.5, -8.5), "seed")))
                .isInstanceOf(IllegalArgumentException.class);

        // and inside passes
        UUID inside = areas.create(new AreaUseCase.Create(cityId, "Baixa", 0,
                Polygon.box(38.65, -9.2, 38.75, -9.1), "seed"));
        assertThat(inside).isNotNull();
    }

    @Test
    void aCityWithoutPolygonAcceptsNoAreas() {
        UUID countryId = countries.create(new CountryUseCase.Create("GR", name("Greece", "Griechenland"), null, "seed"));
        UUID cityId = cities.create(new CityUseCase.Create(countryId, name("Athens", "Athen"), 0, "Africa/Cairo",
                Polygon.box(37.9, 23.6, 38.1, 23.9), null, "seed"));

        // Simulate a pre-refactor row: NULL the polygon behind the aggregate's back, then forget it.
        em.flush();
        em.createNativeQuery("update cities set polygon = null where id = ?1")
                .setParameter(1, cityId).executeUpdate();
        em.clear();

        assertThatThrownBy(() -> areas.create(new AreaUseCase.Create(cityId, "Plaka", 0,
                Polygon.box(37.95, 23.7, 38.0, 23.75), "seed")))
                .isInstanceOf(GeographyException.CityPolygonMissing.class);

        // drawing the city polygon opens the door again
        cities.updatePolygon(new CityUseCase.UpdatePolygon(cityId, Polygon.box(37.9, 23.6, 38.1, 23.9)));
        assertThat(areas.create(new AreaUseCase.Create(cityId, "Plaka", 0,
                Polygon.box(37.95, 23.7, 38.0, 23.75), "seed"))).isNotNull();
    }

    @Test
    void redrawingTheCityPolygonCannotOrphanAreas() {
        UUID countryId = countries.create(new CountryUseCase.Create("MA", name("Morocco", "Marokko"), null, "seed"));
        UUID cityId = cities.create(new CityUseCase.Create(countryId, name("Agadir", "Agadir"), 0, "Africa/Cairo",
                Polygon.box(30.3, -9.7, 30.5, -9.5), null, "seed"));
        areas.create(new AreaUseCase.Create(cityId, "Marina", 0,
                Polygon.box(30.40, -9.65, 30.45, -9.60), "seed"));

        // shrinking the city below the Marina is refused — and names the orphan
        assertThatThrownBy(() -> cities.updatePolygon(new CityUseCase.UpdatePolygon(cityId,
                Polygon.box(30.30, -9.70, 30.35, -9.66))))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("Marina");

        // growing the outline is fine
        cities.updatePolygon(new CityUseCase.UpdatePolygon(cityId, Polygon.box(30.2, -9.8, 30.6, -9.4)));
    }

    @Test
    void redrawingAnAreaPolygonStaysInsideTheCity() {
        UUID countryId = countries.create(new CountryUseCase.Create("TN", name("Tunisia", "Tunesien"), null, "seed"));
        UUID cityId = cities.create(new CityUseCase.Create(countryId, name("Tunis", "Tunis"), 0, "Africa/Cairo",
                Polygon.box(36.7, 10.0, 36.9, 10.3), null, "seed"));
        UUID areaId = areas.create(new AreaUseCase.Create(cityId, "Medina", 0,
                Polygon.box(36.75, 10.1, 36.80, 10.15), "seed"));

        assertThatThrownBy(() -> areas.updatePolygon(new AreaUseCase.UpdatePolygon(areaId,
                Polygon.box(37.5, 11.0, 37.6, 11.1))))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("outside the city polygon");

        areas.updatePolygon(new AreaUseCase.UpdatePolygon(areaId, Polygon.box(36.72, 10.05, 36.85, 10.2)));
    }

    @Test
    void cityPolygonsMayNotOverlap() {
        UUID countryId = countries.create(new CountryUseCase.Create("JO", name("Jordan", "Jordanien"), null, "seed"));
        cities.create(new CityUseCase.Create(countryId, name("Amman", "Amman"), 0, "Africa/Cairo",
                Polygon.box(31.8, 35.8, 32.0, 36.0), null, "seed"));

        // a second city overlapping Amman is refused — and names it
        assertThatThrownBy(() -> cities.create(new CityUseCase.Create(countryId, name("Sprawl", "Sprawl"), 0,
                "Africa/Cairo", Polygon.box(31.9, 35.9, 32.1, 36.1), null, "seed")))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("amman");

        // clearly apart is fine…
        UUID zarqa = cities.create(new CityUseCase.Create(countryId, name("Zarqa", "Sarka"), 0, "Africa/Cairo",
                Polygon.box(32.5, 36.5, 32.7, 36.7), null, "seed"));

        // …until a redraw pushes it onto Amman
        assertThatThrownBy(() -> cities.updatePolygon(new CityUseCase.UpdatePolygon(zarqa,
                Polygon.box(31.9, 35.9, 32.1, 36.1))))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("amman");
    }

    @Test
    void areasOfOneCityMayNotOverlap() {
        UUID countryId = countries.create(new CountryUseCase.Create("CY", name("Cyprus", "Zypern"), null, "seed"));
        UUID cityId = cities.create(new CityUseCase.Create(countryId, name("Limassol", "Limassol"), 0, "Africa/Cairo",
                Polygon.box(34.6, 32.9, 34.8, 33.2), null, "seed"));
        areas.create(new AreaUseCase.Create(cityId, "Old Town", 0,
                Polygon.box(34.65, 33.0, 34.70, 33.05), "seed"));

        // overlapping a sibling is refused — and names it
        assertThatThrownBy(() -> areas.create(new AreaUseCase.Create(cityId, "Overlay", 0,
                Polygon.box(34.68, 33.03, 34.72, 33.08), "seed")))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("Old Town");

        // clearly apart is fine…
        UUID marina = areas.create(new AreaUseCase.Create(cityId, "Marina", 0,
                Polygon.box(34.72, 33.10, 34.75, 33.15), "seed"));

        // …until a redraw pushes it onto the Old Town
        assertThatThrownBy(() -> areas.updatePolygon(new AreaUseCase.UpdatePolygon(marina,
                Polygon.box(34.66, 33.01, 34.71, 33.06))))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("Old Town");
    }

    @Test
    void cityUnderMissingCountryIsRejected() {
        assertThatThrownBy(() -> cities.create(
                new CityUseCase.Create(UUID.randomUUID(), name("Ghost", "Geist"), 0, "Africa/Cairo",
                        Polygon.box(27.0, 33.0, 27.5, 33.9), null, "seed")))
                .isInstanceOf(GeographyException.CountryNotFound.class);
    }

    @Test
    void deactivatedCountryIsExcludedFromTheActiveQuery() {
        UUID id = countries.create(new CountryUseCase.Create("IT", name("Italy", "Italien"), null, "seed"));

        countries.changeState(new CountryUseCase.ChangeState(id, true));
        assertThat(queries.activeCountries()).extracting(CountryView::id).contains(id);

        countries.changeState(new CountryUseCase.ChangeState(id, false));
        assertThat(queries.activeCountries()).extracting(CountryView::id).doesNotContain(id);
    }

    @Test
    void coverImageIsUploadedOnCreateAndDeletedViaEventOnRemove(AssertablePublishedEvents events) {
        MockMultipartFile image = new MockMultipartFile("image", "flag.png", "image/png", PNG);

        UUID id = countries.create(new CountryUseCase.Create("NL", name("Netherlands", "Niederlande"), image, "seed"));

        UUID mediaId = queries.country(id).orElseThrow().coverImageId();
        assertThat(mediaId).as("cover image uploaded and assigned by the use case").isNotNull();

        countries.removeCoverImage(new CountryUseCase.RemoveCoverImage(id));

        assertThat(queries.country(id).orElseThrow().coverImageId()).isNull();
        assertThat(events).contains(MediaEvent.DeleteRequested.ById.class)
                .matching(event -> event.mediaId().equals(mediaId.toString()));
    }
}
