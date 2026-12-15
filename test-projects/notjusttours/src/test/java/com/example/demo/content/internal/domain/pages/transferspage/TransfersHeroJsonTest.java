package com.example.demo.content.internal.domain.pages.transferspage;

import static org.assertj.core.api.Assertions.assertThat;

import com.example.demo.content.internal.domain.pages.Section;
import com.example.demo.language.Language;
import com.example.demo.shared.infrastructure.SharedJsonMapper;
import org.junit.jupiter.api.Test;

/**
 * The {@link TransfersHero} default round-trips through the shared Jackson mapper as a polymorphic {@link Section}: the
 * {@code transfersHero} discriminator selects the record, {@code visible} + the two trust chips survive, and every field
 * of copy is filled for all 12 storefront languages.
 */
class TransfersHeroJsonTest {

    @Test
    void heroDefaultsRoundTripAsASectionInEveryLanguage() {
        Section original = TransfersHero.defaults();

        String json = SharedJsonMapper.INSTANCE.writeValueAsString(original);
        assertThat(json).contains("\"type\":\"transfersHero\"");

        Section back = SharedJsonMapper.INSTANCE.readValue(json, Section.class);
        assertThat(back).isInstanceOf(TransfersHero.class);
        TransfersHero hero = (TransfersHero) back;

        assertThat(hero.key()).isEqualTo("hero");
        assertThat(hero.visible()).isTrue();
        assertThat(hero.background()).isNull();
        assertThat(hero.trustChips()).hasSize(2);

        // Every copy field carries all 12 languages.
        assertThat(hero.eyebrow().raw()).hasSize(Language.values().length);
        assertThat(hero.headline().raw()).hasSize(Language.values().length);
        assertThat(hero.subheadline().raw()).hasSize(Language.values().length);
        hero.trustChips().forEach(chip -> assertThat(chip.raw()).hasSize(Language.values().length));

        // Spot-check a couple of translations survived the round-trip.
        assertThat(hero.headline().get(Language.ENGLISH)).isEqualTo("Your ride is waiting the moment you land");
        assertThat(hero.trustChips().get(0).get(Language.ENGLISH)).isEqualTo("Flight tracking & free wait time");
        assertThat(hero.eyebrow().get(Language.GERMAN)).isEqualTo("Flughafen- & Hoteltransfers");
    }
}
