package com.example.demo.content.internal.domain.pages.layoutpage;

import static org.assertj.core.api.Assertions.assertThat;

import com.example.demo.content.internal.domain.pages.PageDefaults;
import com.example.demo.content.internal.domain.pages.Section;
import com.example.demo.shared.infrastructure.SharedJsonMapper;
import java.util.List;
import org.junit.jupiter.api.Test;
import tools.jackson.core.type.TypeReference;

/** The site chrome ships as content and survives the polymorphic round-trip. */
class LayoutPageJsonTest {

    private static final TypeReference<List<Section>> SECTION_LIST = new TypeReference<>() {};

    private static List<Section> roundTrip() {
        List<Section> sections = PageDefaults.forKey("layout").orElseThrow();
        String json = SharedJsonMapper.INSTANCE.writerFor(SECTION_LIST).writeValueAsString(sections);
        return SharedJsonMapper.INSTANCE.readValue(json, SECTION_LIST);
    }

    @Test
    void layoutShipsTheFooterBannerAndNotFound() {
        List<Section> back = roundTrip();

        assertThat(back).hasSize(3);
        assertThat(back.get(0)).isInstanceOf(SiteFooter.class);
        assertThat(back.get(1)).isInstanceOf(CookieBanner.class);
        assertThat(back.get(2)).isInstanceOf(NotFoundContent.class);
    }

    @Test
    void theFooterCarriesOnlyThePaymentRow() {
        SiteFooter footer = (SiteFooter) roundTrip().getFirst();

        // Payment brands are spelled the same in every language, and change whenever the payment setup does.
        assertThat(footer.paymentBadges()).containsExactly("VISA", "Mastercard", "Amex", "PayPal", "Apple Pay");
        // Everything else left, and each departure had a reason: the WORDS went to the storefront's translation
        // catalogues (a label resolved on the server only updates after a re-render, so the footer lagged the rest
        // of the page on a language switch), and the SOCIAL PROFILES went to the company page, beside the WhatsApp
        // number they belong with.
        assertThat(SiteFooter.class.getRecordComponents())
                .extracting(java.lang.reflect.RecordComponent::getName)
                .containsExactly("key", "visible", "paymentBadges");
    }

    @Test
    void layoutIsRegisteredAndOnlyItsOwnSectionsMaySaveToIt() {
        assertThat(PageDefaults.isRegistered("layout")).isTrue();
        assertThat(PageDefaults.allowedSectionTypes("layout"))
                .containsExactlyInAnyOrder(SiteFooter.class, CookieBanner.class, NotFoundContent.class);
    }
}
