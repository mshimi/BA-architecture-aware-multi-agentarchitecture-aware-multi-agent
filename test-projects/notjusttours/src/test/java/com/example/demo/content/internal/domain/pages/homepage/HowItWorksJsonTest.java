package com.example.demo.content.internal.domain.pages.homepage;

import static org.assertj.core.api.Assertions.assertThat;

import com.example.demo.content.internal.domain.pages.Section;
import com.example.demo.language.Language;
import com.example.demo.shared.infrastructure.SharedJsonMapper;
import org.junit.jupiter.api.Test;

/**
 * The {@link HowItWorks} default round-trips as a polymorphic {@link Section}: {@code type} discriminator, the section
 * + each step's {@code visible} flag, the four numbered steps (with their icon keys), the assurance bar, and all copy
 * in every language. The English copy matches the storefront's current section.
 */
class HowItWorksJsonTest {

    @Test
    void howItWorksDefaultsRoundTripAsASectionInEveryLanguage() {
        Section original = HowItWorks.defaults();

        String json = SharedJsonMapper.INSTANCE.writeValueAsString(original);
        assertThat(json).contains("\"type\":\"howItWorks\"");

        Section back = SharedJsonMapper.INSTANCE.readValue(json, Section.class);
        assertThat(back).isInstanceOf(HowItWorks.class);
        HowItWorks how = (HowItWorks) back;

        assertThat(how.visible()).isTrue();
        assertThat(how.heading().get(Language.ENGLISH)).isEqualTo("Book your adventure in four simple steps");
        assertThat(how.heading().raw()).hasSize(Language.values().length);

        assertThat(how.steps()).hasSize(4);
        HowItWorks.Step first = how.steps().get(0);
        assertThat(first.number()).isEqualTo(1);
        assertThat(first.icon()).isEqualTo("search");
        assertThat(first.visible()).isTrue();
        assertThat(first.title().get(Language.ENGLISH)).isEqualTo("Find your experience");
        assertThat(first.body().raw()).hasSize(Language.values().length);
        assertThat(how.steps().get(3).icon()).isEqualTo("smile");

        assertThat(how.assurance().title().get(Language.ENGLISH)).isEqualTo("Booked with confidence");
        assertThat(how.assurance().body().raw()).hasSize(Language.values().length);
    }
}
