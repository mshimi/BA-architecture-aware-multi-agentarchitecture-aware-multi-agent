package com.example.demo.content.internal.domain.pages.contactpage;

import static org.assertj.core.api.Assertions.assertThat;

import com.example.demo.content.internal.domain.pages.PageDefaults;
import com.example.demo.content.internal.domain.pages.Section;
import com.example.demo.content.internal.domain.pages.seo.SeoMeta;
import com.example.demo.language.Language;
import com.example.demo.shared.infrastructure.SharedJsonMapper;
import java.util.List;
import org.junit.jupiter.api.Test;
import tools.jackson.core.type.TypeReference;

/**
 * The contact page ships as content and survives the polymorphic round-trip. The load-bearing detail is that no
 * section stores a contact address: the cards name a channel and the hours row names a company field, so a phone
 * number or an opening time is written once on the company page and everything else follows it.
 */
class ContactPageJsonTest {

    private static final TypeReference<List<Section>> SECTION_LIST = new TypeReference<>() {};

    /** The page's bands after a round trip. The {@code seo} section is metadata, not a band — see the legal test. */
    private static List<Section> roundTrip() {
        List<Section> sections = PageDefaults.forKey("contact").orElseThrow();
        String json = SharedJsonMapper.INSTANCE.writerFor(SECTION_LIST).writeValueAsString(sections);
        return SharedJsonMapper.INSTANCE.readValue(json, SECTION_LIST).stream()
                .filter(section -> !(section instanceof SeoMeta))
                .toList();
    }

    @Test
    void contactShipsItsSixSectionsInOrder() {
        List<Section> back = roundTrip();

        assertThat(back).hasSize(6);
        assertThat(back.get(0)).isInstanceOf(ContactHero.class);
        assertThat(back.get(1)).isInstanceOf(ContactChannels.class);
        assertThat(back.get(2)).isInstanceOf(ContactForm.class);
        assertThat(back.get(3)).isInstanceOf(ContactHelp.class);
        assertThat(back.get(4)).isInstanceOf(ContactHours.class);
        assertThat(back.get(5)).isInstanceOf(ContactUrgent.class);
    }

    @Test
    void aChannelCardNamesItsKindRatherThanStoringAnAddress() {
        ContactChannels channels = (ContactChannels) roundTrip().get(1);

        assertThat(channels.channels()).extracting(ContactChannels.Channel::kind)
                .containsExactly("whatsapp", "email", "phone");
        // Only WhatsApp overrides the printed line ("Chat with us"); the other two print the company's own address.
        assertThat(channels.channels().get(0).value().get(Language.ENGLISH)).isEqualTo("Chat with us");
        assertThat(channels.channels().get(1).value().get(Language.ENGLISH)).isEmpty();
        assertThat(channels.channels().get(2).value().get(Language.ENGLISH)).isEmpty();
    }

    @Test
    void theHoursRowsQuoteCompanyFieldsRatherThanRepeatingThem() {
        ContactHours hours = (ContactHours) roundTrip().get(4);

        // Two rows, not three. The office row was removed: it printed a street address under "Büro" and that
        // address was invented — the real one is the founder's home and is deliberately unpublished, so there is no
        // office to name. The imprint carries the serviceable address the law requires; a contact card should not
        // repeat it as though staff sat there.
        assertThat(hours.rows()).hasSize(2);
        assertThat(hours.rows().get(0).value().get(Language.ENGLISH)).isEqualTo("{openingHours}");

        // The day-of-travel row promises the EMERGENCY number, not a driver's. It used to say "your driver's number
        // is on your voucher" — a claim about a document we generate, which that document does not carry.
        assertThat(hours.rows().get(1).value().get(Language.ENGLISH))
                .contains("24/7")
                .contains("emergency number")
                .doesNotContain("driver");
        assertThat(hours.rows()).allSatisfy(row -> assertThat(row.value().get(Language.ENGLISH))
                .as("no row may quote a street address any more")
                .doesNotContain("{street}"));
    }

    @Test
    void theHeroAndConsentCopyCarryTheirPlaceholdersThrough() {
        List<Section> back = roundTrip();

        assertThat(((ContactHero) back.get(0)).body().get(Language.ENGLISH))
                .contains("{city}").contains("{openingHours}");
        assertThat(((ContactForm) back.get(2)).consent().get(Language.ENGLISH))
                .contains("[terms](/terms)").contains("[privacy policy](/privacy)");
    }

    @Test
    void contactIsRegisteredAndOnlyItsOwnSectionsMaySaveToIt() {
        assertThat(PageDefaults.isRegistered("contact")).isTrue();
        assertThat(PageDefaults.allowedSectionTypes("contact")).containsExactlyInAnyOrder(ContactHero.class,
                ContactChannels.class, ContactForm.class, ContactHelp.class, ContactHours.class, ContactUrgent.class,
                SeoMeta.class);
    }
}
