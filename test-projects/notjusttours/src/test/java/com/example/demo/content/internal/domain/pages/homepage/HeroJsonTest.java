package com.example.demo.content.internal.domain.pages.homepage;

import static org.assertj.core.api.Assertions.assertThat;

import com.example.demo.content.internal.domain.pages.Section;
import com.example.demo.language.Language;
import com.example.demo.shared.infrastructure.SharedJsonMapper;
import org.junit.jupiter.api.Test;

/**
 * The {@link Hero} default round-trips through the shared Jackson mapper as a polymorphic {@link Section}: the
 * {@code type} discriminator selects the record, {@code visible} + the badge list survive, and every field of copy is
 * filled for all 12 storefront languages.
 */
class HeroJsonTest {

    @Test
    void heroDefaultsRoundTripAsASectionInEveryLanguage() {
        Section original = Hero.defaults();

        String json = SharedJsonMapper.INSTANCE.writeValueAsString(original);
        assertThat(json).contains("\"type\":\"hero\"");

        Section back = SharedJsonMapper.INSTANCE.readValue(json, Section.class);
        assertThat(back).isInstanceOf(Hero.class);
        Hero hero = (Hero) back;

        assertThat(hero.visible()).isTrue();
        assertThat(hero.background()).isNull();
        assertThat(hero.highlights()).hasSize(4);

        // Every copy field carries all 12 languages.
        assertThat(hero.eyebrow().raw()).hasSize(Language.values().length);
        assertThat(hero.headline().raw()).hasSize(Language.values().length);
        assertThat(hero.subheadline().raw()).hasSize(Language.values().length);
        hero.highlights().forEach(badge -> assertThat(badge.raw()).hasSize(Language.values().length));

        // Spot-check a couple of translations survived the round-trip.
        assertThat(hero.headline().get(Language.ENGLISH)).isEqualTo("Not just tours. Unforgettable experiences.");
        assertThat(hero.headline().get(Language.FRENCH))
                .isEqualTo("Pas seulement des excursions. Des expériences inoubliables.");
        assertThat(hero.highlights().get(0).get(Language.GERMAN)).isEqualTo("Kostenlose Stornierung");
    }
}
