package com.example.demo.content.internal.domain.pages.homepage;

import static org.assertj.core.api.Assertions.assertThat;

import com.example.demo.content.internal.domain.pages.Section;
import com.example.demo.language.Language;
import com.example.demo.shared.infrastructure.SharedJsonMapper;
import org.junit.jupiter.api.Test;

/**
 * The {@link Testimonials} section is header copy only since the storefront went to real reviews — and rows
 * saved BEFORE the slimming still carry the old quotes/rating-badge fields in their stored JSON. Both facts
 * are pinned here: the slim record round-trips, and legacy JSON with the dead fields still loads (Jackson
 * ignores properties the record no longer knows — if that default ever changes, this test fails before a
 * stored homepage does).
 */
class TestimonialsJsonTest {

    @Test
    void testimonialsDefaultsRoundTripAsASectionInEveryLanguage() {
        Section original = Testimonials.defaults();

        String json = SharedJsonMapper.INSTANCE.writeValueAsString(original);
        assertThat(json).contains("\"type\":\"testimonials\"");

        Section back = SharedJsonMapper.INSTANCE.readValue(json, Section.class);
        assertThat(back).isInstanceOf(Testimonials.class);
        Testimonials testimonials = (Testimonials) back;

        assertThat(testimonials.visible()).isTrue();
        assertThat(testimonials.eyebrow().raw()).hasSize(Language.values().length);
        assertThat(testimonials.heading().get(Language.ENGLISH)).isEqualTo("Travellers love us");
        assertThat(testimonials.heading().raw()).hasSize(Language.values().length);
        assertThat(testimonials.subheading().raw()).hasSize(Language.values().length);
    }

    @Test
    void aRowSavedBeforeTheSlimmingStillLoads() {
        // The shape an admin saved when quotes and the rating badge were still content.
        String legacy = """
                {"type":"testimonials","key":"testimonials","visible":true,
                 "eyebrow":{"ENGLISH":"Testimonials"},
                 "heading":{"ENGLISH":"Travellers love us"},
                 "subheading":{"ENGLISH":"Here's what guests said."},
                 "ratingValue":"4.9","ratingScale":"5.0",
                 "ratingCaption":{"ENGLISH":"Based on 12,000+ reviews"},
                 "quotes":[{"visible":true,"name":"Marie L.",
                            "quote":{"ENGLISH":"Magical."},
                            "attribution":{"ENGLISH":"France"}}]}""";

        Section back = SharedJsonMapper.INSTANCE.readValue(legacy, Section.class);

        assertThat(back).isInstanceOf(Testimonials.class);
        Testimonials testimonials = (Testimonials) back;
        assertThat(testimonials.visible()).isTrue();
        assertThat(testimonials.heading().get(Language.ENGLISH)).isEqualTo("Travellers love us");
    }
}
