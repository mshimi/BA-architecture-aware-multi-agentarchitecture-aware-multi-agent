package com.example.demo.content.internal.domain.pages.transferspage;

import static org.assertj.core.api.Assertions.assertThat;

import com.example.demo.content.internal.domain.pages.Section;
import com.example.demo.language.Language;
import com.example.demo.shared.infrastructure.SharedJsonMapper;
import org.junit.jupiter.api.Test;

/**
 * The {@link TransfersWhy} default round-trips through the shared Jackson mapper as a polymorphic {@link Section}: the
 * {@code transfersWhy} discriminator selects the record, the four {@link TransfersWhy.Reason} cards and the
 * {@link TransfersWhy.Assurance} bar survive, and every field of copy is filled for all 12 storefront languages.
 */
class TransfersWhyJsonTest {

    @Test
    void whyDefaultsRoundTripAsASectionInEveryLanguage() {
        Section original = TransfersWhy.defaults();

        String json = SharedJsonMapper.INSTANCE.writeValueAsString(original);
        assertThat(json).contains("\"type\":\"transfersWhy\"");

        Section back = SharedJsonMapper.INSTANCE.readValue(json, Section.class);
        assertThat(back).isInstanceOf(TransfersWhy.class);
        TransfersWhy why = (TransfersWhy) back;

        assertThat(why.key()).isEqualTo("why");
        assertThat(why.visible()).isTrue();
        assertThat(why.reasons()).hasSize(4);
        assertThat(why.assurance()).isNotNull();

        // Every top-level copy field carries all 12 languages.
        assertThat(why.eyebrow().raw()).hasSize(Language.values().length);
        assertThat(why.headline().raw()).hasSize(Language.values().length);
        assertThat(why.intro().raw()).hasSize(Language.values().length);

        // Each reason keeps its icon key and full 12-language copy.
        why.reasons().forEach(reason -> {
            assertThat(reason.iconKey()).isNotBlank();
            assertThat(reason.title().raw()).hasSize(Language.values().length);
            assertThat(reason.body().raw()).hasSize(Language.values().length);
        });

        // Spot-check the structure and a couple of translations survived the round-trip.
        assertThat(why.headline().get(Language.ENGLISH)).isEqualTo("Your transfer, timed to your flight");
        assertThat(why.reasons().get(0).iconKey()).isEqualTo("plane");
        assertThat(why.reasons().get(0).title().get(Language.ENGLISH)).isEqualTo("We follow your flight");
        assertThat(why.assurance().iconKey()).isEqualTo("badge-check");
        assertThat(why.assurance().title().get(Language.ENGLISH)).isEqualTo("On time, or we make it right");
        assertThat(why.assurance().body().get(Language.FRENCH)).isNotBlank();
    }
}
