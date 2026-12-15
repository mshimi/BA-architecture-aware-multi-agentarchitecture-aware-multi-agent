package com.example.demo.content.internal.domain.pages.auth;

import static org.assertj.core.api.Assertions.assertThat;

import com.example.demo.content.internal.domain.pages.PageDefaults;
import com.example.demo.content.internal.domain.pages.Section;
import com.example.demo.language.Language;
import com.example.demo.shared.infrastructure.SharedJsonMapper;
import java.util.List;
import org.junit.jupiter.api.Test;
import tools.jackson.core.type.TypeReference;

/** The login / register pages are registered, ship a translatable aside, and the aside round-trips as a section. */
class AuthPagesTest {

    @Test
    void authPagesAreRegisteredWithAnAsideAndAnEmptyBackground() {
        for (String key : List.of("login", "register", "forgot-password", "reset-password", "login-totp",
                "register-success")) {
            assertThat(PageDefaults.isRegistered(key)).as(key).isTrue();
            List<Section> sections = PageDefaults.forKey(key).orElseThrow();
            assertThat(sections).as(key).hasSize(1);
            assertThat(sections.get(0)).as(key).isInstanceOf(AuthAside.class);
            // No background image ships by default — each page gets its own via an admin upload.
            assertThat(((AuthAside) sections.get(0)).background()).as(key).isNull();
        }
    }

    /**
     * verify-email is the one auth page with TWO asides — the success and expired-link posters of the same route —
     * told apart by their section key, each independently editable and hideable.
     */
    @Test
    void verifyEmailShipsTwoAsidesDistinguishedByKey() {
        assertThat(PageDefaults.isRegistered("verify-email")).isTrue();
        List<Section> sections = PageDefaults.forKey("verify-email").orElseThrow();

        assertThat(sections).hasSize(2).allSatisfy(s -> assertThat(s).isInstanceOf(AuthAside.class));
        assertThat(sections).extracting(Section::key)
                .containsExactly(AuthAside.KEY_SUCCESS, AuthAside.KEY_ERROR);
        assertThat(sections).extracting(Section::key).doesNotHaveDuplicates();

        assertThat(((AuthAside) sections.get(0)).heading().get(Language.ENGLISH)).isEqualTo("You're all set.");
        assertThat(((AuthAside) sections.get(1)).heading().get(Language.ENGLISH)).isEqualTo("That link didn't work.");
        assertThat(((AuthAside) sections.get(0)).background()).isNull();
        assertThat(((AuthAside) sections.get(1)).background()).isNull();
    }

    /** Every new aside ships copy in all 12 languages, like the original four. */
    @Test
    void newAsidesShipCopyInEveryLanguage() {
        for (AuthAside aside : List.of(AuthAside.totp(), AuthAside.registerSuccess(), AuthAside.verifyEmailSuccess(),
                AuthAside.verifyEmailError())) {
            assertThat(aside.eyebrow().raw()).as(aside.key()).hasSize(Language.values().length);
            assertThat(aside.heading().raw()).as(aside.key()).hasSize(Language.values().length);
            assertThat(aside.subheading().raw()).as(aside.key()).hasSize(Language.values().length);
            assertThat(aside.highlights()).as(aside.key()).hasSize(5);
        }
    }

    @Test
    void asidesShipCopyInEveryLanguageAndRoundTripAsSections() {
        AuthAside login = AuthAside.login();
        assertThat(login.heading().get(Language.ENGLISH)).isEqualTo("Your next adventure is one tap away.");
        assertThat(login.eyebrow().raw()).hasSize(Language.values().length);
        assertThat(login.highlights()).hasSize(5);
        assertThat(AuthAside.register().heading().get(Language.GERMAN)).isEqualTo("Planen Sie unvergessliche Reisen.");

        TypeReference<List<Section>> listType = new TypeReference<>() {};
        String json = SharedJsonMapper.INSTANCE.writerFor(listType).writeValueAsString(List.<Section>of(login));
        assertThat(json).contains("\"type\":\"authAside\"");
        assertThat(SharedJsonMapper.INSTANCE.readValue(json, listType).get(0)).isInstanceOf(AuthAside.class);
    }
}
