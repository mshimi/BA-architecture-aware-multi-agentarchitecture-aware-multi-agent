package com.example.demo.geography.internal.domain.location;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.example.demo.geography.LocationType;
import com.example.demo.language.Language;
import com.example.demo.shared.domain.i18n.Translated;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.Test;

/** The en_name rules of the geo refactor — pure domain, no Spring. */
class LocationTest {

    @Test
    void aPlainDisplayNameFillsEveryLanguageAndTheEnglishColumn() {
        var location = Location.add(UUID.randomUUID(), "  Atlantis Hotel  ", LocationType.HOTEL, "atlantis",
                null, null, null, null, null);

        // The Translated name is filled in EVERY language with the same value, so ENGLISH — and with
        // it enName — is the display name verbatim (the aggregate exposes no name() accessor; the
        // read side's Detail projection carries the translated map).
        assertThat(location.enName()).isEqualTo("Atlantis Hotel");

        assertThatThrownBy(() -> Location.add(UUID.randomUUID(), "  ", LocationType.HOTEL, "blank",
                null, null, null, null, null))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("displayName");
    }

    @Test
    void enNameFollowsEnglishAndFallsBackAlphabetically() {
        var location = Location.add(UUID.randomUUID(),
                new Translated<>(Map.of(Language.ENGLISH, "Movie Gate", Language.GERMAN, "Movie Gate DE")),
                LocationType.HOTEL, "movie-gate", null, null, null, null, null);
        assertThat(location.enName()).isEqualTo("Movie Gate"); // ENGLISH wins

        // no ENGLISH → the alphabetically-first other language, mirroring the V2 backfill's order by t.key
        location.rename(new Translated<>(Map.of(
                Language.GERMAN, "Tor", Language.FRENCH, "Porte")));
        assertThat(location.enName()).isEqualTo("Porte"); // FRENCH < GERMAN

        assertThatThrownBy(() -> location.rename(new Translated<>(Map.of())))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("translation");
    }

    @Test
    void aPlainRenameMovesTheSlugWithTheName() {
        var location = Location.add(UUID.randomUUID(), "Atlantis Hotel", LocationType.HOTEL, "atlantis",
                null, null, null, null, null);

        location.rename("  Mövenpick Résort ");

        assertThat(location.enName()).isEqualTo("Mövenpick Résort");
        assertThat(location.slug()).isEqualTo("movenpick-resort"); // the slug follows the plain rename

        // the TRANSLATED overload keeps the slug fixed (D4) — only the plain path moves it
        location.rename(new Translated<>(Map.of(Language.ENGLISH, "Renamed Again")));
        assertThat(location.slug()).isEqualTo("movenpick-resort");

        // a name that slugs to nothing is refused before it can wreck the identifier
        assertThatThrownBy(() -> location.rename("!!!"))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("slug");
    }
}
