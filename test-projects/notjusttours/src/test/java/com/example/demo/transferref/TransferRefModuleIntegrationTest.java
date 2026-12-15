package com.example.demo.transferref;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.example.demo.geography.LocationType;
import com.example.demo.language.Language;
import com.example.demo.shared.domain.i18n.Translated;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.modulith.test.ApplicationModuleTest;
import org.springframework.modulith.test.ApplicationModuleTest.BootstrapMode;
import org.springframework.modulith.test.AssertablePublishedEvents;
import org.springframework.transaction.annotation.Transactional;

/**
 * Integration tests for the {@code transferref} module's review points: drives the real use-case handler and
 * the query reader, asserting persistence, the {@code StateChanged} event, the JSON round-trip of both the
 * translated label and the route rules through the {@code TransferReviewPointView.Detail} projection, slug
 * uniqueness, and the per-leg route resolution the review module depends on.
 */
@ApplicationModuleTest(BootstrapMode.ALL_DEPENDENCIES)
@Transactional
class TransferRefModuleIntegrationTest {

    @Autowired TransferReviewPointUseCase reviewPoints;
    @Autowired VehicleUseCase vehicles;
    @Autowired TransferExtraUseCase extras;
    @Autowired TransferRefQueries transferRefs;

    private static Translated<String> text(String english, String german) {
        return new Translated<>(Map.of(Language.ENGLISH, english, Language.GERMAN, german));
    }

    private UUID create(String english, String german, List<RouteRule> routes, int sortOrder) {
        return reviewPoints.create(new TransferReviewPointUseCase.Create(
                text(english, german), "plane", routes, sortOrder, "admin@example.com"));
    }

    private UUID createActive(String english, String german, List<RouteRule> routes, int sortOrder) {
        UUID id = create(english, german, routes, sortOrder);
        reviewPoints.update(new TransferReviewPointUseCase.Update(id, null, null, null, null, true));
        return id;
    }

    @Test
    void createPublishesEventAndProjectsLabelAndRoutes(AssertablePublishedEvents events) {
        RouteRule departure = RouteRule.of(LocationType.HOTEL, LocationType.AIRPORT);

        UUID id = create("Flight pickup", "Flughafen-Abholung", List.of(departure), 3);

        assertThat(events).contains(TransferRefEvent.TransferReviewPointStateChanged.class)
                .matching(event -> event.transferReviewPointId().equals(id));

        TransferReviewPointView.Detail detail = transferRefs.transferReviewPoint(id).orElseThrow();
        assertThat(detail.slug()).isEqualTo("flight-pickup");
        assertThat(detail.label(Language.GERMAN)).isEqualTo("Flughafen-Abholung");
        assertThat(detail.iconKey()).isEqualTo("plane");
        assertThat(detail.sortOrder()).isEqualTo(3);
        assertThat(detail.active()).isFalse();
        // The JSON list of value objects survives the constructor projection.
        assertThat(detail.routes()).containsExactly(departure);
    }

    @Test
    void aDuplicateEnglishLabelIsRejected() {
        create("Driver", "Fahrer", List.of(RouteRule.general()), 0);

        assertThatThrownBy(() -> create("Driver", "Chauffeur", List.of(RouteRule.general()), 1))
                .isInstanceOf(TransferRefException.SlugAlreadyExists.class);
    }

    @Test
    void aLabelWithoutEnglishIsRejected() {
        Translated<String> germanOnly = new Translated<>(Map.of(Language.GERMAN, "Fahrer"));

        assertThatThrownBy(() -> reviewPoints.create(new TransferReviewPointUseCase.Create(
                germanOnly, null, List.of(RouteRule.general()), 0, "admin@example.com")))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void routeResolutionIsDirectionSensitiveAndIncludesGeneralPoints() {
        UUID departure = createActive("Flight pickup", "Flughafen-Abholung",
                List.of(RouteRule.of(LocationType.HOTEL, LocationType.AIRPORT)), 1);
        UUID arrival = createActive("Waiting at arrivals", "Wartezeit bei Ankunft",
                List.of(RouteRule.of(LocationType.AIRPORT, LocationType.HOTEL)), 2);
        UUID general = createActive("Driver friendliness", "Freundlichkeit des Fahrers",
                List.of(RouteRule.general()), 0);
        UUID parked = createActive("Parked topic", "Geparktes Thema", List.of(), 9);

        assertThat(ids(transferRefs.transferReviewPointsForRoute(LocationType.HOTEL, LocationType.AIRPORT)))
                .containsExactly(general, departure)   // sort order, then slug
                .doesNotContain(arrival, parked);

        assertThat(ids(transferRefs.transferReviewPointsForRoute(LocationType.AIRPORT, LocationType.HOTEL)))
                .containsExactly(general, arrival);

        // A leg whose place types were never captured resolves to the general points only.
        assertThat(ids(transferRefs.transferReviewPointsForRoute(null, null))).containsExactly(general);
    }

    @Test
    void onlyActivePointsAreResolved() {
        UUID general = createActive("Driver friendliness", "Freundlichkeit des Fahrers",
                List.of(RouteRule.general()), 0);
        create("Vehicle cleanliness", "Sauberkeit des Fahrzeugs", List.of(RouteRule.general()), 1); // inactive

        assertThat(ids(transferRefs.activeTransferReviewPoints())).containsExactly(general);

        reviewPoints.update(new TransferReviewPointUseCase.Update(general, null, null, null, null, false));

        assertThat(transferRefs.activeTransferReviewPoints()).isEmpty();
        assertThat(transferRefs.transferReviewPointsForRoute(LocationType.HOTEL, LocationType.AIRPORT)).isEmpty();
    }

    @Test
    void editingRoutesChangesWhereThePointApplies() {
        UUID id = createActive("Flight pickup", "Flughafen-Abholung",
                List.of(RouteRule.of(LocationType.HOTEL, LocationType.AIRPORT)), 0);

        reviewPoints.update(new TransferReviewPointUseCase.Update(id, null, null,
                List.of(RouteRule.of(LocationType.AIRPORT, LocationType.HOTEL)), null, null));

        assertThat(transferRefs.transferReviewPointsForRoute(LocationType.HOTEL, LocationType.AIRPORT)).isEmpty();
        assertThat(ids(transferRefs.transferReviewPointsForRoute(LocationType.AIRPORT, LocationType.HOTEL)))
                .containsExactly(id);
    }

    @Test
    void searchFiltersByTextAndActiveState() {
        UUID pickup = create("Flight pickup", "Flughafen-Abholung",
                List.of(RouteRule.of(LocationType.HOTEL, LocationType.AIRPORT)), 0);
        createActive("Driver friendliness", "Freundlichkeit des Fahrers", List.of(RouteRule.general()), 1);

        assertThat(transferRefs.searchTransferReviewPoints(
                new TransferRefSearch.TransferReviewPoint("flight", null, null, false, 0, 20)).items())
                .extracting(TransferReviewPointView.Detail::id).containsExactly(pickup);

        // The German translation matches too.
        assertThat(transferRefs.searchTransferReviewPoints(
                new TransferRefSearch.TransferReviewPoint("freundlich", null, null, false, 0, 20)).total())
                .isEqualTo(1);

        assertThat(transferRefs.searchTransferReviewPoints(
                new TransferRefSearch.TransferReviewPoint(null, false, null, false, 0, 20)).items())
                .extracting(TransferReviewPointView.Detail::id).containsExactly(pickup);
    }

    private static List<UUID> ids(List<TransferReviewPointView.Summary> summaries) {
        return summaries.stream().map(TransferReviewPointView.Summary::id).toList();
    }

    // ── Vehicle / TransferExtra: uniqueness (F2), atomic PATCH with half-group rejection (F1), pax guard (F3) ──

    @Test
    void aDuplicateVehicleIdentityIsRejectedCaseInsensitively() {
        vehicles.create(new VehicleUseCase.Create("Toyota", "Corolla", VehicleCategory.SEDAN));

        assertThatThrownBy(() -> vehicles.create(new VehicleUseCase.Create("toyota", "COROLLA",
                VehicleCategory.SEDAN)))
                .isInstanceOf(TransferRefException.DuplicateVehicle.class);

        // Same make/model in a different category is a different reference row — allowed.
        vehicles.create(new VehicleUseCase.Create("Toyota", "Corolla", VehicleCategory.SUV));
    }

    @Test
    void renamingAVehicleOntoAnotherIdentityIsRejected() {
        vehicles.create(new VehicleUseCase.Create("Toyota", "Corolla", VehicleCategory.SEDAN));
        UUID golf = vehicles.create(new VehicleUseCase.Create("VW", "Golf", VehicleCategory.SEDAN));

        assertThatThrownBy(() -> vehicles.update(new VehicleUseCase.Update(golf, "Toyota", "Corolla", null)))
                .isInstanceOf(TransferRefException.DuplicateVehicle.class);
    }

    @Test
    void aHalfSuppliedVehicleRenameIsRejectedNotSilentlyDropped() {
        UUID id = vehicles.create(new VehicleUseCase.Create("VW", "Golf", VehicleCategory.SEDAN));

        assertThatThrownBy(() -> vehicles.update(new VehicleUseCase.Update(id, "VW", null, true)))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("together");

        // Rejected atomically: the active toggle riding along must not have been applied either (F1).
        assertThat(transferRefs.vehicle(id).orElseThrow().active()).isFalse();
    }

    @Test
    void aDuplicateExtraEnglishTitleIsRejected() {
        extras.create(new TransferExtraUseCase.Create(text("Child seat", "Kindersitz"), null, 45, 45, 65, 1));

        assertThatThrownBy(() -> extras.create(new TransferExtraUseCase.Create(
                text("child SEAT", "Kindersitz 2"), null, 40, 40, 60, 1)))
                .isInstanceOf(TransferRefException.DuplicateTransferExtra.class);
    }

    @Test
    void aHalfSuppliedExtraSpecGroupIsRejected() {
        UUID id = extras.create(new TransferExtraUseCase.Create(text("Surfboard", "Surfbrett"), null, 200, 50, 10, 1));

        assertThatThrownBy(() -> extras.update(new TransferExtraUseCase.Update(
                id, null, null, 210.0, null, null, null, true)))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("together");
    }

    @Test
    void aNegativePaxValueIsRejectedInTheDomainNotJustTheWebEdge() {
        // The Excel importer bypasses web-edge bean validation — the domain must hold the line (F3).
        assertThatThrownBy(() -> extras.create(new TransferExtraUseCase.Create(
                text("Bad extra", "Kaputt"), null, 1, 1, 1, -1)))
                .isInstanceOf(IllegalArgumentException.class);
    }

    // ── activeExtras: what the storefront search form is allowed to offer ────────────────────────────────

    @Test
    void activeExtrasOffersOnlyTheAssignableOnesBulkiestFirst() {
        UUID bulky = extras.create(new TransferExtraUseCase.Create(
                text("Surfboard rack", "Surfbrett-Träger"), null, 200, 50, 10, 3));
        UUID slim = extras.create(new TransferExtraUseCase.Create(
                text("Folding chair", "Klappstuhl"), null, 40, 40, 60, 1));
        UUID withdrawn = extras.create(new TransferExtraUseCase.Create(
                text("Retired extra", "Ausgemustert"), null, 10, 10, 10, 2));

        // Extras start inactive — a traveller must never be offered something that cannot be assigned.
        assertThat(transferRefs.activeExtras()).extracting(TransferExtraView::id)
                .doesNotContain(bulky, slim, withdrawn);

        activate(bulky);
        activate(slim);

        assertThat(transferRefs.activeExtras()).extracting(TransferExtraView::id)
                .containsSubsequence(bulky, slim)
                .doesNotContain(withdrawn);
    }

    @Test
    void anExtraWithdrawnAfterBeingOfferedDropsOutOfTheStorefrontList() {
        UUID id = extras.create(new TransferExtraUseCase.Create(
                text("Seasonal extra", "Saisonal"), null, 20, 20, 20, 1));
        activate(id);
        assertThat(transferRefs.activeExtras()).extracting(TransferExtraView::id).contains(id);

        extras.update(new TransferExtraUseCase.Update(id, null, null, null, null, null, null, false));

        assertThat(transferRefs.activeExtras()).extracting(TransferExtraView::id).doesNotContain(id);
    }

    private void activate(UUID id) {
        extras.update(new TransferExtraUseCase.Update(id, null, null, null, null, null, null, true));
    }
}
