package com.example.demo.transferref.internal.domain.transferreviewpoint;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.example.demo.geography.LocationType;
import com.example.demo.language.Language;
import com.example.demo.shared.domain.i18n.Translated;
import com.example.demo.transferref.RouteRule;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;

/**
 * The aggregate's own rules: PATCH semantics (an omitted facet is untouched, a blank icon clears), the
 * born-inactive lifecycle, and route matching — exact pairs are direction-sensitive, the general rule matches
 * everything, and a point with no rules applies nowhere. No getters on the aggregate, so state is read back
 * reflectively (as {@code ReviewPointTest} does in {@code excursionref}).
 */
class TransferReviewPointTest {

    private static Translated<String> text(String value) {
        return new Translated<>(Map.of(Language.ENGLISH, value));
    }

    private static TransferReviewPoint point() {
        return point(List.of(RouteRule.of(LocationType.HOTEL, LocationType.AIRPORT)));
    }

    private static TransferReviewPoint point(List<RouteRule> routes) {
        return TransferReviewPoint.register(text("Flight pickup"), "flight-pickup", "plane", routes, 0, "admin");
    }

    private static String icon(TransferReviewPoint target) {
        return (String) ReflectionTestUtils.getField(target, "iconKey");
    }

    @SuppressWarnings("unchecked")
    private static List<RouteRule> routes(TransferReviewPoint target) {
        return (List<RouteRule>) ReflectionTestUtils.getField(target, "routes");
    }

    private static boolean active(TransferReviewPoint target) {
        return (boolean) ReflectionTestUtils.getField(target, "active");
    }

    // ── PATCH semantics ────────────────────────────────────────────────────────────────────────────────

    @Test
    void labelOnlyUpdateKeepsTheIconAndTheRoutes() {
        TransferReviewPoint reviewPoint = point();

        reviewPoint.update(text("Pickup for the flight"), null, null, null);

        assertThat(icon(reviewPoint)).isEqualTo("plane");
        assertThat(routes(reviewPoint)).containsExactly(RouteRule.of(LocationType.HOTEL, LocationType.AIRPORT));
    }

    @Test
    void blankIconClearsExplicitly() {
        TransferReviewPoint reviewPoint = point();

        reviewPoint.update(null, "  ", null, null);

        assertThat(icon(reviewPoint)).isNull();
    }

    @Test
    void newIconReplaces() {
        TransferReviewPoint reviewPoint = point();

        reviewPoint.update(null, " medal ", null, null);

        assertThat(icon(reviewPoint)).isEqualTo("medal");
    }

    @Test
    void anEmptyUpdateChangesNothing() {
        TransferReviewPoint reviewPoint = point();

        reviewPoint.update(null, null, null, null);

        assertThat(icon(reviewPoint)).isEqualTo("plane");
        assertThat(routes(reviewPoint)).hasSize(1);
    }

    @Test
    void anEmptyRouteListParksThePoint() {
        TransferReviewPoint reviewPoint = point();

        reviewPoint.update(null, null, List.of(), null);

        assertThat(routes(reviewPoint)).isEmpty();
        assertThat(reviewPoint.appliesTo(LocationType.HOTEL, LocationType.AIRPORT)).isFalse();
    }

    // ── Lifecycle ──────────────────────────────────────────────────────────────────────────────────────

    @Test
    void isBornInactiveAndActivationIsIdempotent() {
        TransferReviewPoint reviewPoint = point();
        assertThat(active(reviewPoint)).isFalse();

        reviewPoint.activate();
        reviewPoint.activate();
        assertThat(active(reviewPoint)).isTrue();

        reviewPoint.deactivate();
        assertThat(active(reviewPoint)).isFalse();
    }

    // ── Route matching ─────────────────────────────────────────────────────────────────────────────────

    @Test
    void anExactRuleMatchesOnlyItsOwnDirection() {
        TransferReviewPoint departure = point();

        assertThat(departure.appliesTo(LocationType.HOTEL, LocationType.AIRPORT)).isTrue();
        assertThat(departure.appliesTo(LocationType.AIRPORT, LocationType.HOTEL)).isFalse();
        assertThat(departure.appliesTo(LocationType.PORT, LocationType.HOTEL)).isFalse();
    }

    @Test
    void aGeneralPointAppliesToEveryRoute() {
        TransferReviewPoint general = point(List.of(RouteRule.general()));

        assertThat(general.appliesTo(LocationType.HOTEL, LocationType.AIRPORT)).isTrue();
        assertThat(general.appliesTo(LocationType.AIRPORT, LocationType.HOTEL)).isTrue();
        assertThat(general.appliesTo(LocationType.RESTAURANT, LocationType.PORT)).isTrue();
    }

    @Test
    void aPointWithoutRulesAppliesNowhere() {
        TransferReviewPoint parked = point(List.of());

        assertThat(parked.appliesTo(LocationType.HOTEL, LocationType.AIRPORT)).isFalse();
        assertThat(parked.appliesTo(null, null)).isFalse();
    }

    @Test
    void duplicateRulesAreDedupedKeepingTheOrderSent() {
        RouteRule departure = RouteRule.of(LocationType.HOTEL, LocationType.AIRPORT);

        TransferReviewPoint reviewPoint = point(List.of(departure, RouteRule.general(), departure));

        assertThat(routes(reviewPoint)).containsExactly(departure, RouteRule.general());
    }

    @Test
    void aOneSidedRuleIsRejected() {
        assertThatThrownBy(() -> point(List.of(new RouteRule(LocationType.HOTEL, null))))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("both a start and a target");
    }
}
