package com.example.demo.content.internal.domain.pages;

import static org.assertj.core.api.Assertions.assertThat;

import com.example.demo.content.internal.domain.pages.homepage.Destinations;
import com.example.demo.content.internal.domain.pages.homepage.FaqSection;
import com.example.demo.content.internal.domain.pages.homepage.Hero;
import com.example.demo.content.internal.domain.pages.homepage.TopSellers;
import com.example.demo.content.internal.domain.pages.homepage.HowItWorks;
import com.example.demo.content.internal.domain.pages.homepage.Services;
import com.example.demo.content.internal.domain.pages.homepage.Testimonials;
import com.example.demo.content.internal.domain.pages.homepage.WhyChooseUs;
import com.example.demo.shared.infrastructure.SharedJsonMapper;
import java.util.List;
import org.junit.jupiter.api.Test;
import tools.jackson.core.type.TypeReference;

/**
 * The page-defaults registry ships the home page (with the hero) and nothing for unknown pages, and a page's typed
 * sections round-trip as a polymorphic JSON array through the mapper that persists the {@code sections} jsonb column.
 */
class PageDefaultsTest {

    @Test
    void homeShipsTheHeroAndServicesDefaults() {
        List<Section> sections = PageDefaults.forKey("home").orElseThrow();

        assertThat(sections).hasSize(10); // eight rendered bands + the seo prose band + the SeoMeta head section
        assertThat(sections.get(0)).isInstanceOf(Hero.class);
        assertThat(sections.get(1)).isInstanceOf(Services.class);
        assertThat(sections.get(2)).isInstanceOf(HowItWorks.class);
        assertThat(sections.get(3)).isInstanceOf(Destinations.class);
        assertThat(sections.get(4)).isInstanceOf(TopSellers.class);
        assertThat(sections.get(5)).isInstanceOf(WhyChooseUs.class);
        assertThat(sections.get(6)).isInstanceOf(Testimonials.class);
        assertThat(sections.get(7)).isInstanceOf(FaqSection.class);
    }

    @Test
    void anUnknownPageHasNoDefault() {
        assertThat(PageDefaults.forKey("about-us")).isEmpty();
    }

    @Test
    void onlyRegisteredPagesAreAllowedToBeSaved() {
        assertThat(PageDefaults.isRegistered("home")).isTrue();
        assertThat(PageDefaults.isRegistered("about")).isTrue();
        assertThat(PageDefaults.isRegistered("about-us")).isFalse();
    }

    @Test
    void sectionsRoundTripAsAPolymorphicList() {
        List<Section> sections = PageDefaults.forKey("home").orElseThrow();
        // Serialize with the declared List<Section> type — as Hibernate's FormatMapper does for the jsonb column —
        // so the polymorphic `type` discriminator is written (a bare writeValueAsString erases the element type).
        TypeReference<List<Section>> listType = new TypeReference<>() {};

        String json = SharedJsonMapper.INSTANCE.writerFor(listType).writeValueAsString(sections);
        assertThat(json).contains("\"type\":\"hero\"");

        List<Section> back = SharedJsonMapper.INSTANCE.readValue(json, listType);
        assertThat(back).hasSize(10);
        assertThat(back.get(0)).isInstanceOf(Hero.class);
        assertThat(back.get(1)).isInstanceOf(Services.class);
        assertThat(back.get(2)).isInstanceOf(HowItWorks.class);
        assertThat(back.get(3)).isInstanceOf(Destinations.class);
        assertThat(back.get(4)).isInstanceOf(TopSellers.class);
        assertThat(back.get(5)).isInstanceOf(WhyChooseUs.class);
        assertThat(back.get(6)).isInstanceOf(Testimonials.class);
        assertThat(back.get(7)).isInstanceOf(FaqSection.class);
    }
}
