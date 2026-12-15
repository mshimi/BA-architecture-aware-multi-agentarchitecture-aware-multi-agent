package com.example.demo.content.internal.domain.pages;

import static org.assertj.core.api.Assertions.assertThat;

import com.example.demo.content.internal.domain.pages.careerspage.CareersRoles;
import com.example.demo.content.internal.domain.pages.partnerspage.PartnersReach;
import com.example.demo.content.internal.domain.pages.seo.SeoMeta;
import com.example.demo.language.Language;
import com.example.demo.shared.infrastructure.SharedJsonMapper;
import java.util.List;
import org.junit.jupiter.api.Test;
import tools.jackson.core.type.TypeReference;

/**
 * The recruitment pages and the search-metadata section. Two facts are load-bearing enough to pin down: the careers
 * page ships <strong>no job adverts</strong>, and every routed page carries its own {@code seo} section.
 */
class RecruitAndSeoJsonTest {

    private static final TypeReference<List<Section>> SECTION_LIST = new TypeReference<>() {};

    /** Every page key that has a storefront route, and so needs search metadata. */
    private static final List<String> ROUTED_PAGES = List.of("home", "about", "excursions", "transfers", "faq",
            "terms", "privacy", "cookies", "imprint", "contact", "careers", "partners");

    private static List<Section> roundTrip(String pageKey) {
        List<Section> sections = PageDefaults.forKey(pageKey).orElseThrow();
        String json = SharedJsonMapper.INSTANCE.writerFor(SECTION_LIST).writeValueAsString(sections);
        return SharedJsonMapper.INSTANCE.readValue(json, SECTION_LIST);
    }

    private static SeoMeta seoOf(String pageKey) {
        return (SeoMeta) roundTrip(pageKey).stream()
                .filter(SeoMeta.class::isInstance)
                .findFirst()
                .orElseThrow(() -> new AssertionError("page '" + pageKey + "' ships no seo section"));
    }

    @Test
    void careersShipsItsSixSections() {
        assertThat(roundTrip("careers")).hasSize(7); // six bands + the seo section
        assertThat(PageDefaults.allowedSectionTypes("careers")).hasSize(7);
    }

    @Test
    void partnersShipsItsSevenSections() {
        assertThat(roundTrip("partners")).hasSize(8); // seven bands + the seo section
        assertThat(((PartnersReach) roundTrip("partners").get(1)).captions()).hasSize(4);
    }

    @Test
    void careersShipsNoJobAdvertsButKeepsAWorkingEmptyState() {
        CareersRoles roles = (CareersRoles) roundTrip("careers").get(3);

        // The four openings that used to be hard-coded were placeholder content. Inventing adverts on a live
        // careers page invites real applications for jobs that do not exist.
        assertThat(roles.roles()).isEmpty();
        // The band stays visible: its empty state is a proper invitation, not a gap.
        assertThat(roles.visible()).isTrue();
        assertThat(roles.emptyHeading().get(Language.ENGLISH)).isNotBlank();
        assertThat(roles.emptyCtaLabel().get(Language.ENGLISH)).isNotBlank();
    }

    @Test
    void everyRoutedPageCarriesItsOwnSearchMetadata() {
        assertThat(ROUTED_PAGES).allSatisfy(pageKey -> {
            SeoMeta seo = seoOf(pageKey);
            assertThat(seo.title().get(Language.ENGLISH)).as("title of %s", pageKey).isNotBlank();
            assertThat(seo.description().get(Language.ENGLISH)).as("description of %s", pageKey).isNotBlank();
            assertThat(seo.shareImage()).as("share image of %s ships empty", pageKey).isNull();
        });
    }

    @Test
    void thePagesWithNoRouteCarryNoSearchMetadata() {
        // `company` and `layout` are settings records riding the page machinery — nothing crawls them.
        assertThat(PageDefaults.allowedSectionTypes("company")).doesNotContain(SeoMeta.class);
        assertThat(PageDefaults.allowedSectionTypes("layout")).doesNotContain(SeoMeta.class);
    }

    @Test
    void everyPageKeyIsEitherRoutedOrDeliberatelyNot() {
        // Guards the next page someone adds: it lands in one list or the other, rather than silently shipping
        // without search metadata.
        List<String> unrouted = List.of("company", "layout", "login", "register", "forgot-password",
                "reset-password", "login-totp", "register-success", "verify-email");
        assertThat(PageDefaults.registeredKeys())
                .containsExactlyInAnyOrderElementsOf(
                        java.util.stream.Stream.concat(ROUTED_PAGES.stream(), unrouted.stream()).toList());
    }
}
