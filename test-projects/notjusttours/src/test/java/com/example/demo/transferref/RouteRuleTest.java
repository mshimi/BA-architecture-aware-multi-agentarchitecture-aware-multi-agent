package com.example.demo.transferref;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.example.demo.geography.LocationType;
import com.example.demo.shared.infrastructure.SharedJsonMapper;
import java.util.List;
import org.junit.jupiter.api.Test;

/**
 * The matching rules a transfer review point is resolved by: exact {@code start → target} pairs are
 * direction-sensitive, the general rule matches everything, and there are no one-sided wildcards — with the
 * validation deliberately in {@link RouteRule#of} rather than the canonical constructor, which Jackson and
 * Hibernate call.
 */
class RouteRuleTest {

    @Test
    void generalRuleMatchesEveryRoute() {
        RouteRule general = RouteRule.general();

        assertThat(general.isGeneral()).isTrue();
        assertThat(general.matches(LocationType.HOTEL, LocationType.AIRPORT)).isTrue();
        assertThat(general.matches(LocationType.PORT, LocationType.RESTAURANT)).isTrue();
        assertThat(general.matches(null, null)).isTrue();
    }

    @Test
    void exactRuleIsDirectionSensitive() {
        RouteRule departure = RouteRule.of(LocationType.HOTEL, LocationType.AIRPORT);

        assertThat(departure.matches(LocationType.HOTEL, LocationType.AIRPORT)).isTrue();
        assertThat(departure.matches(LocationType.AIRPORT, LocationType.HOTEL)).isFalse();
        assertThat(departure.matches(LocationType.HOTEL, LocationType.PORT)).isFalse();
    }

    @Test
    void exactRuleDoesNotMatchAnUnknownRoute() {
        assertThat(RouteRule.of(LocationType.HOTEL, LocationType.AIRPORT).matches(null, null)).isFalse();
    }

    @Test
    void ofCanonicalizesTheGeneralRule() {
        assertThat(RouteRule.of(null, null)).isEqualTo(RouteRule.general());
    }

    @Test
    void ofRejectsAOneSidedRule() {
        assertThatThrownBy(() -> RouteRule.of(LocationType.HOTEL, null))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("both a start and a target");

        assertThatThrownBy(() -> RouteRule.of(null, LocationType.AIRPORT))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void theStoredJsonIsExactlyStartAndTarget() {
        // The rules live in a jsonb column: a derived accessor leaking in as a property (isGeneral() ->
        // "general") is written to the database and then rejected on read by Hibernate's strict mapper.
        String json = SharedJsonMapper.INSTANCE.writeValueAsString(
                List.of(RouteRule.of(LocationType.HOTEL, LocationType.AIRPORT), RouteRule.general()));

        assertThat(json).isEqualTo("[{\"start\":\"HOTEL\",\"target\":\"AIRPORT\"},{\"start\":null,\"target\":null}]");
        assertThat(SharedJsonMapper.INSTANCE.readValue(json, RouteRule[].class))
                .containsExactly(RouteRule.of(LocationType.HOTEL, LocationType.AIRPORT), RouteRule.general());
    }

    @Test
    void theCanonicalConstructorAcceptsAOneSidedRuleButItIsNotWellFormed() {
        // Jackson (request bodies) and Hibernate's JSON mapper (row loads) call this constructor: a throw
        // there would be an opaque 400 / an unloadable row. The web edge checks isWellFormed() instead.
        RouteRule malformed = new RouteRule(LocationType.HOTEL, null);

        assertThat(malformed.isWellFormed()).isFalse();
        assertThat(RouteRule.of(LocationType.HOTEL, LocationType.AIRPORT).isWellFormed()).isTrue();
        assertThat(RouteRule.general().isWellFormed()).isTrue();
    }
}
