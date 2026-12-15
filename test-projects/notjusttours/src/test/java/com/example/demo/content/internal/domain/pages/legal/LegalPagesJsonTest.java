package com.example.demo.content.internal.domain.pages.legal;

import static org.assertj.core.api.Assertions.assertThat;

import com.example.demo.content.internal.domain.pages.Clause;
import com.example.demo.content.internal.domain.pages.PageDefaults;
import com.example.demo.content.internal.domain.pages.Section;
import com.example.demo.content.internal.domain.pages.cookiespage.CookieTable;
import com.example.demo.content.internal.domain.pages.cookiespage.CookiesClauses;
import com.example.demo.content.internal.domain.pages.cookiespage.CookiesIntro;
import com.example.demo.content.internal.domain.pages.imprintpage.ImprintCards;
import com.example.demo.content.internal.domain.pages.imprintpage.ImprintDisclosures;
import com.example.demo.content.internal.domain.pages.imprintpage.ImprintIntro;
import com.example.demo.content.internal.domain.pages.privacypage.PrivacyClauses;
import com.example.demo.content.internal.domain.pages.seo.SeoMeta;
import com.example.demo.content.internal.domain.pages.privacypage.PrivacyIntro;
import com.example.demo.content.internal.domain.pages.termspage.TermsClauses;
import com.example.demo.content.internal.domain.pages.termspage.TermsIntro;
import com.example.demo.language.Language;
import com.example.demo.shared.infrastructure.SharedJsonMapper;
import java.util.List;
import org.junit.jupiter.api.Test;
import tools.jackson.core.type.TypeReference;

/**
 * The four legal pages ship as content: each registers with its sections in render order, and the whole set survives
 * the polymorphic round-trip through the mapper that persists the {@code sections} jsonb column — the clause bodies,
 * their anchors and the cookie table's rows included, since a document that lost a clause on save would be worse than
 * one that was never editable.
 */
class LegalPagesJsonTest {

    private static final TypeReference<List<Section>> SECTION_LIST = new TypeReference<>() {};

    /**
     * The page's sections after a round trip, minus the {@code seo} section. Every routed page carries one, but it
     * is metadata rather than a band on the page — asserting on it here would make each of these tests fail the next
     * time search copy changes, which is not what any of them is about.
     */
    private static List<Section> roundTrip(String pageKey) {
        List<Section> sections = PageDefaults.forKey(pageKey).orElseThrow();
        String json = SharedJsonMapper.INSTANCE.writerFor(SECTION_LIST).writeValueAsString(sections);
        return SharedJsonMapper.INSTANCE.readValue(json, SECTION_LIST).stream()
                .filter(section -> !(section instanceof SeoMeta))
                .toList();
    }

    @Test
    void termsShipsHeaderClausesAndCta() {
        List<Section> back = roundTrip("terms");

        assertThat(back).hasSize(3);
        assertThat(back.get(0)).isInstanceOf(TermsIntro.class);
        assertThat(back.get(2)).isInstanceOf(LegalCta.class);

        TermsClauses clauses = (TermsClauses) back.get(1);
        assertThat(clauses.clauses()).hasSize(16);
        assertThat(clauses.clauses()).extracting(Clause::anchor)
                .containsExactly("about", "booking", "prices", "withdrawal", "changes-by-you", "cancellations",
                        "changes-by-us", "excursions", "transfers", "your-responsibilities", "liability", "complaints",
                        "content", "changes-to-terms", "law", "contact");
    }

    @Test
    void privacyShipsTwelveClauses() {
        List<Section> back = roundTrip("privacy");

        assertThat(back).hasSize(3);
        assertThat(back.get(0)).isInstanceOf(PrivacyIntro.class);
        assertThat(back.get(2)).isInstanceOf(LegalCta.class);
        assertThat(((PrivacyClauses) back.get(1)).clauses()).hasSize(12);
    }

    @Test
    void cookiesShipsTheClausesAndTheTableOfActualCookies() {
        List<Section> back = roundTrip("cookies");

        assertThat(back).hasSize(4);
        assertThat(back.get(0)).isInstanceOf(CookiesIntro.class);
        assertThat(((CookiesClauses) back.get(1)).clauses()).hasSize(7);
        assertThat(back.get(3)).isInstanceOf(LegalCta.class);

        CookieTable table = (CookieTable) back.get(2);
        // The table argues for the clause it sits under, so it names it rather than floating to the end.
        assertThat(table.afterAnchor()).isEqualTo("essential");
        // The literal names on the wire, in table order: the necessary ones, the consent record itself, and the
        // analytics pair that is only ever set once a visitor has accepted analytics.
        assertThat(table.rows()).extracting(CookieTable.Row::name)
                .containsExactly("access_token", "XSRF-TOKEN", "lang", "currency", "ACC", "ACC_LABEL",
                        "cookie_consent", "lang_hint", "_ga", "_ga_*");
    }

    @Test
    void imprintShipsHeaderCardLabelsAndDisclosures() {
        List<Section> back = roundTrip("imprint");

        assertThat(back).hasSize(3);
        assertThat(back.get(0)).isInstanceOf(ImprintIntro.class);
        assertThat(((ImprintCards) back.get(1)).rowLabels()).hasSize(6);
        assertThat(((ImprintDisclosures) back.get(2)).disclosures()).hasSize(5);
    }

    @Test
    void aCalloutSurvivesTheRoundTripAndAClauseWithoutOneStaysNull() {
        List<Clause> clauses = ((TermsClauses) roundTrip("terms").get(1)).clauses();

        Clause booking = clauses.stream().filter(c -> c.anchor().equals("booking")).findFirst().orElseThrow();
        assertThat(booking.callout()).isNotNull();
        assertThat(booking.callout().title().get(Language.ENGLISH)).isEqualTo("Your voucher is your ticket");

        Clause prices = clauses.stream().filter(c -> c.anchor().equals("prices")).findFirst().orElseThrow();
        assertThat(prices.callout()).isNull();
    }

    @Test
    void clausesCarryEveryLanguageThroughTheRoundTripBesideAuthoritativeEnglish() {
        Clause about = ((TermsClauses) roundTrip("terms").get(1)).clauses().getFirst();

        // All twelve are supplied, and the point of asserting it *here* rather than only in TermsTranslationsTest is
        // the round trip: these clauses persist as one jsonb column, and a mapper that dropped the non-English keys
        // on save would look identical on a fresh boot and lose eleven languages on the first admin edit.
        for (Language language : Language.values()) {
            assertThat(about.body().getExact(language)).as("%s", language).isPresent();
        }
        assertThat(about.body().get(Language.GERMAN)).isNotEqualTo(about.body().get(Language.ENGLISH));

        // English stays AUTHORITATIVE, and the clause says so — with the carve-out mandatory consumer law requires,
        // since a choice of authoritative language cannot strip a consumer of their home protections.
        assertThat(about.body().get(Language.ENGLISH)).contains("English version");
        assertThat(about.body().get(Language.GERMAN))
                .contains("maßgeblich ist die englische Fassung")
                .contains("zwingendes Verbraucherrecht");

        // The clause still interpolates the brand, but no longer the legal name. Naming the trader inline made the
        // opening paragraph read "… mean <a person's name>, a company registered in …", which is wrong twice over:
        // the business is a sole trader rather than a company, and the terms do not need to name the human being
        // when the imprint already must. It points at the imprint instead — one canonical identity, not two copies
        // that can drift.
        assertThat(about.body().get(Language.ENGLISH))
                .contains("{tradingName}")
                .doesNotContain("{legalName}")
                .contains("[imprint](/imprint)");
    }

    @Test
    void everyLegalPageIsRegisteredAndSaveable() {
        assertThat(PageDefaults.registeredKeys()).contains("terms", "privacy", "cookies", "imprint");
        assertThat(PageDefaults.allowedSectionTypes("terms"))
                .containsExactlyInAnyOrder(TermsIntro.class, TermsClauses.class, LegalCta.class, SeoMeta.class);
        // The shared CTA belongs to three pages at once, and to no other.
        assertThat(PageDefaults.allowedSectionTypes("imprint")).doesNotContain(LegalCta.class);
        assertThat(PageDefaults.allowedSectionTypes("home")).doesNotContain(LegalCta.class);
    }
}
