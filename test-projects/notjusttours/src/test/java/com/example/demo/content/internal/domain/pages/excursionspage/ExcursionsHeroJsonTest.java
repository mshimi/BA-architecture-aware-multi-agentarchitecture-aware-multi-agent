package com.example.demo.content.internal.domain.pages.excursionspage;

import static org.assertj.core.api.Assertions.assertThat;

import com.example.demo.content.internal.domain.pages.Section;
import com.example.demo.language.Language;
import com.example.demo.shared.infrastructure.SharedJsonMapper;
import org.junit.jupiter.api.Test;

/**
 * The {@link ExcursionsHero} default round-trips through the shared Jackson mapper as a polymorphic {@link Section}: the
 * {@code excursionsHero} discriminator selects the record, {@code visible} + the (empty) background survive, and every
 * field of copy is filled for all 12 storefront languages.
 */
class ExcursionsHeroJsonTest {

    @Test
    void heroDefaultsRoundTripAsASectionInEveryLanguage() {
        Section original = ExcursionsHero.defaults();

        String json = SharedJsonMapper.INSTANCE.writeValueAsString(original);
        assertThat(json).contains("\"type\":\"excursionsHero\"");

        Section back = SharedJsonMapper.INSTANCE.readValue(json, Section.class);
        assertThat(back).isInstanceOf(ExcursionsHero.class);
        ExcursionsHero hero = (ExcursionsHero) back;

        assertThat(hero.key()).isEqualTo("hero");
        assertThat(hero.visible()).isTrue();
        assertThat(hero.background()).isNull();

        // Every copy field carries all 12 languages.
        assertThat(hero.eyebrow().raw()).hasSize(Language.values().length);
        assertThat(hero.headline().raw()).hasSize(Language.values().length);
        assertThat(hero.subheadline().raw()).hasSize(Language.values().length);

        // Spot-check a couple of translations survived the round-trip.
        assertThat(hero.headline().get(Language.ENGLISH)).isEqualTo("Your next adventure starts here");
        assertThat(hero.headline().get(Language.GERMAN)).isEqualTo("Ihr nächstes Abenteuer beginnt hier");
        assertThat(hero.eyebrow().get(Language.FRENCH)).isEqualTo("Explorez les expériences");
    }
}
