package com.example.demo.content.internal.domain.pages.homepage;

import static org.assertj.core.api.Assertions.assertThat;

import com.example.demo.content.internal.domain.pages.Section;
import com.example.demo.language.Language;
import com.example.demo.shared.infrastructure.SharedJsonMapper;
import org.junit.jupiter.api.Test;

/**
 * The {@link Services} default round-trips through the shared mapper as a polymorphic {@link Section}: the
 * {@code type} discriminator selects it, the section + each card's {@code visible} flag survive, cards keep their CTA
 * {@link com.example.demo.content.internal.domain.pages.Link link} and background, and all copy is in every language.
 */
class ServicesJsonTest {

    @Test
    void servicesDefaultsRoundTripAsASectionWithCardsInEveryLanguage() {
        Section original = Services.defaults();

        String json = SharedJsonMapper.INSTANCE.writeValueAsString(original);
        assertThat(json).contains("\"type\":\"services\"");

        Section back = SharedJsonMapper.INSTANCE.readValue(json, Section.class);
        assertThat(back).isInstanceOf(Services.class);
        Services services = (Services) back;

        assertThat(services.visible()).isTrue();
        assertThat(services.heading().raw()).hasSize(Language.values().length);
        assertThat(services.subheading().raw()).hasSize(Language.values().length);
        assertThat(services.cards()).hasSize(3);

        ServiceCard first = services.cards().get(0);
        assertThat(first.visible()).isTrue();
        assertThat(first.background()).isNull();
        assertThat(first.link().href()).isEqualTo("/excursions");
        assertThat(first.link().external()).isFalse();
        assertThat(first.link().label().raw()).hasSize(Language.values().length);
        assertThat(first.title().get(Language.ENGLISH)).isEqualTo("Day excursions");
        assertThat(first.title().get(Language.FRENCH)).isEqualTo("Excursions à la journée");
        assertThat(first.description().raw()).hasSize(Language.values().length);
    }
}
