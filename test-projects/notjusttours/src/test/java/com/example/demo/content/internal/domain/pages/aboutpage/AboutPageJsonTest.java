package com.example.demo.content.internal.domain.pages.aboutpage;

import static org.assertj.core.api.Assertions.assertThat;

import com.example.demo.content.internal.domain.pages.Section;
import com.example.demo.language.Language;
import com.example.demo.shared.infrastructure.SharedJsonMapper;
import java.util.List;
import org.junit.jupiter.api.Test;
import tools.jackson.core.type.TypeReference;

/**
 * The {@link AboutPage} ships seven ordered content sections plus its SEO meta, all round-tripping as a
 * polymorphic {@link Section} list (each with its {@code type} discriminator), and every section's copy is
 * filled for all storefront languages.
 */
class AboutPageJsonTest {

    @Test
    void aboutDefaultsAreSevenSectionsInOrder() {
        List<Section> sections = new AboutPage().sections();

        assertThat(sections).hasSize(8);
        assertThat(sections.get(0)).isInstanceOf(AboutHero.class);
        assertThat(sections.get(1)).isInstanceOf(AboutMission.class);
        assertThat(sections.get(2)).isInstanceOf(AboutStats.class);
        assertThat(sections.get(3)).isInstanceOf(AboutValues.class);
        assertThat(sections.get(4)).isInstanceOf(AboutJourney.class);
        assertThat(sections.get(5)).isInstanceOf(AboutTeam.class);
        assertThat(sections.get(6)).isInstanceOf(AboutCta.class);
        assertThat(sections.get(7))
                .isInstanceOf(com.example.demo.content.internal.domain.pages.seo.SeoMeta.class);
    }

    @Test
    void aboutSectionsRoundTripAsAPolymorphicListInEveryLanguage() {
        List<Section> sections = new AboutPage().sections();
        TypeReference<List<Section>> listType = new TypeReference<>() {};

        String json = SharedJsonMapper.INSTANCE.writerFor(listType).writeValueAsString(sections);
        assertThat(json).contains("\"type\":\"aboutHero\"").contains("\"type\":\"aboutCta\"");

        List<Section> back = SharedJsonMapper.INSTANCE.readValue(json, listType);
        assertThat(back).hasSize(8);

        AboutHero hero = (AboutHero) back.get(0);
        assertThat(hero.heading().get(Language.ENGLISH)).isEqualTo("Local at heart, trusted by the world.");
        assertThat(hero.heading().raw()).hasSize(Language.values().length);
        assertThat(hero.primaryCta().href()).isEqualTo("/excursions");
        assertThat(hero.primaryCta().label().raw()).hasSize(Language.values().length);

        AboutStats stats = (AboutStats) back.get(2);
        assertThat(stats.stats()).hasSize(4);
        assertThat(stats.stats().get(0).value()).isEqualTo("50k+");

        AboutValues values = (AboutValues) back.get(3);
        assertThat(values.values()).hasSize(4);
        assertThat(values.values().get(0).icon()).isEqualTo("heart");
        assertThat(values.values().get(0).title().raw()).hasSize(Language.values().length);

        AboutTeam team = (AboutTeam) back.get(5);
        assertThat(team.members()).hasSize(4);
        assertThat(team.members().get(0).name()).isEqualTo("Mahmoud S.");
        assertThat(team.members().get(0).bio().raw()).hasSize(Language.values().length);
    }
}
