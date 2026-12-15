package com.example.demo.content.internal.domain.pages.companypage;

import static org.assertj.core.api.Assertions.assertThat;

import com.example.demo.content.internal.domain.pages.PageDefaults;
import com.example.demo.content.internal.domain.pages.Section;
import com.example.demo.language.Language;
import com.example.demo.shared.infrastructure.SharedJsonMapper;
import java.util.List;
import org.junit.jupiter.api.Test;
import tools.jackson.core.type.TypeReference;

/**
 * The company details page — a settings record riding the page machinery, not a storefront route. It is registered,
 * ships six sections, round-trips as polymorphic JSON, and every translatable field is filled in all 12 languages
 * (including the proper nouns, which use the same value everywhere so an admin can still localise them later, and the
 * trust figures, whose formatting genuinely differs per language).
 */
class CompanyPageTest {

    private static List<Section> sections() {
        return PageDefaults.forKey(CompanyPage.KEY).orElseThrow();
    }

    @Test
    void isRegisteredWithItsSevenSectionsInOrder() {
        assertThat(PageDefaults.isRegistered("company")).isTrue();

        assertThat(sections()).hasSize(7);
        assertThat(sections().get(0)).isInstanceOf(CompanyIdentity.class);
        assertThat(sections().get(1)).isInstanceOf(CompanyContact.class);
        // Beside the contact details, not on the footer: a profile is how the company is reachable.
        assertThat(sections().get(2)).isInstanceOf(CompanySocials.class);
        assertThat(sections().get(3)).isInstanceOf(CompanyAddress.class);
        assertThat(sections().get(4)).isInstanceOf(CompanyRegistration.class);
        assertThat(sections().get(5)).isInstanceOf(CompanyStats.class);
        assertThat(sections().get(6)).isInstanceOf(CompanyTrust.class);
        assertThat(sections()).extracting(Section::key).doesNotHaveDuplicates();

        // The company's own details must be visible, or /api/frontend/pages filters them out and the storefront
        // shows no company at all. The one deliberate exception is the statistics block: it ships HIDDEN because
        // its figures are invented (50k travellers, a 4.9 average, "8" years) for a company trading since 2026,
        // and a fabricated platform statistic is a misleading commercial practice rather than optimism. It stays
        // registered so the layout survives and an admin can switch it on once the numbers are real.
        assertThat(sections())
                .filteredOn(section -> !(section instanceof CompanyStats))
                .allMatch(Section::visible);
        assertThat(CompanyStats.defaults().visible())
                .as("the invented statistics must not reach the storefront")
                .isFalse();
    }

    @Test
    void roundTripsAsAPolymorphicSectionArray() {
        TypeReference<List<Section>> listType = new TypeReference<>() {};
        String json = SharedJsonMapper.INSTANCE.writerFor(listType).writeValueAsString(sections());

        assertThat(json)
                .contains("\"type\":\"companyIdentity\"")
                .contains("\"type\":\"companyContact\"")
                .contains("\"type\":\"companyAddress\"")
                .contains("\"type\":\"companyRegistration\"")
                .contains("\"type\":\"companyStats\"")
                .contains("\"type\":\"companyTrust\"");

        List<Section> back = SharedJsonMapper.INSTANCE.readValue(json, listType);
        assertThat(back).hasSize(7);
        assertThat(((CompanyContact) back.get(1)).email()).isEqualTo("info@notjusttours.com");
        assertThat(((CompanyAddress) back.get(3)).postalCode()).isEqualTo("44623");
    }

    @Test
    void everyTranslatableFieldIsFilledInAllLanguages() {
        int all = Language.values().length;
        CompanyIdentity identity = (CompanyIdentity) sections().get(0);
        CompanyContact contact = (CompanyContact) sections().get(1);
        CompanyAddress address = (CompanyAddress) sections().get(3);
        CompanyRegistration registration = (CompanyRegistration) sections().get(4);

        assertThat(identity.tagline().raw()).hasSize(all);
        assertThat(contact.openingHours().raw()).hasSize(all);
        assertThat(address.street().raw()).hasSize(all);
        assertThat(address.city().raw()).hasSize(all);
        assertThat(address.region().raw()).hasSize(all);
        assertThat(address.country().raw()).hasSize(all);
        assertThat(registration.court().raw()).hasSize(all);
    }

    @Test
    void regionAndCountryActuallyDifferPerLanguageWhileProperNounsDoNot() {
        CompanyAddress address = (CompanyAddress) sections().get(3);

        assertThat(address.country().get(Language.ENGLISH)).isEqualTo("Germany");
        assertThat(address.country().get(Language.GERMAN)).isEqualTo("Deutschland");
        assertThat(address.region().get(Language.GERMAN)).isEqualTo("Nordrhein-Westfalen");

        // Translations.same() fills every slot with one value — translatable in shape, identical by default.
        assertThat(address.city().get(Language.ENGLISH)).isEqualTo("Herne");
        assertThat(address.city().get(Language.UKRAINIAN)).isEqualTo("Herne");
    }

    @Test
    void logosStartEmptyAndRegistrationDetailsShipAsObviousPlaceholders() {
        CompanyIdentity identity = (CompanyIdentity) sections().get(0);
        assertThat(identity.logoHorizontal()).isNull();
        assertThat(identity.logoVertical()).isNull();

        CompanyRegistration registration = (CompanyRegistration) sections().get(4);
        assertThat(registration.registrationNumber()).isEqualTo("HRB 00000");
        assertThat(registration.vatId()).isEqualTo("DE000000000");
    }

    /**
     * The whole point of centralising the figures: a German visitor must see 4,9 and 50.000+, not 4.9 and 50k+.
     * The per-page stats these replace stored plain strings, so they could not do this.
     */
    @Test
    void statsAreLocalisedNumberFormatsNotPlainStrings() {
        CompanyStats stats = (CompanyStats) sections().get(5);

        assertThat(stats.averageRating().get(Language.ENGLISH)).isEqualTo("4.9");
        assertThat(stats.averageRating().get(Language.GERMAN)).isEqualTo("4,9");
        assertThat(stats.ratingScale().get(Language.GERMAN)).isEqualTo("5,0");
        assertThat(stats.travellers().get(Language.ENGLISH)).isEqualTo("50k+");
        assertThat(stats.travellers().get(Language.GERMAN)).isEqualTo("50.000+");
        assertThat(stats.travellers().get(Language.POLISH)).isEqualTo("50 tys.+");

        // Every figure filled in every language.
        int all = Language.values().length;
        assertThat(stats.travellers().raw()).hasSize(all);
        assertThat(stats.reviews().raw()).hasSize(all);
        assertThat(stats.averageRating().raw()).hasSize(all);
        assertThat(stats.ratingScale().raw()).hasSize(all);
        assertThat(stats.experiences().raw()).hasSize(all);
        assertThat(stats.yearsActive().raw()).hasSize(all);
        assertThat(stats.supportHours().raw()).hasSize(all);
    }

    /** The experiences count had drifted — homepage said 300+, About said 250+. One value now. */
    @Test
    void experiencesCountIsSingleValued() {
        CompanyStats stats = (CompanyStats) sections().get(5);
        assertThat(stats.experiences().get(Language.ENGLISH)).isEqualTo("300+");
        assertThat(stats.experiences().get(Language.GERMAN)).isEqualTo("300+");
    }

    @Test
    void trustShipsTheFiveSharedChipsAndTheSocialProofLine() {
        CompanyTrust trust = (CompanyTrust) sections().get(6);

        assertThat(trust.chips()).hasSize(5);
        assertThat(trust.chips().get(0).get(Language.ENGLISH)).isEqualTo("Free cancellation");
        assertThat(trust.chips().get(4).get(Language.ENGLISH)).isEqualTo("Trusted local guides");
        assertThat(trust.chips()).allSatisfy(chip -> assertThat(chip.raw()).hasSize(Language.values().length));

        // The social-proof line is a PROMISE, not a popularity figure. It used to read "Loved by 50,000+
        // travellers" — invented, for a company trading since 2026 — and the same string sat on every login and
        // registration screen via AuthAside. What replaces it is true on day one and a customer can hold us to it.
        assertThat(trust.socialProof().get(Language.ENGLISH))
                .isEqualTo("Every excursion tested before we list it");
        assertThat(trust.socialProof().get(Language.GERMAN))
                .isEqualTo("Jeder Ausflug wird geprüft, bevor wir ihn anbieten");
        assertThat(trust.socialProof().raw())
                .as("the promise must ship in every language, like the chips beside it")
                .hasSize(Language.values().length);
        assertThat(trust.socialProof().raw().values())
                .as("no traveller-count claim may reappear here")
                .noneMatch(line -> line.matches(".*\\d[\\d.,\\s]*\\+.*"));
    }

    @Test
    void trustRejectsMoreChipsThanARowCanCarry() {
        List<com.example.demo.shared.domain.i18n.Translated<String>> tooMany =
                java.util.stream.IntStream.rangeClosed(0, CompanyTrust.MAX_CHIPS)
                        .mapToObj(i -> com.example.demo.content.internal.domain.pages.Translations.same("chip " + i))
                        .toList();

        org.assertj.core.api.Assertions
                .assertThatThrownBy(() -> new CompanyTrust(CompanyTrust.KEY, true, tooMany, null))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("at most " + CompanyTrust.MAX_CHIPS);
    }
}
