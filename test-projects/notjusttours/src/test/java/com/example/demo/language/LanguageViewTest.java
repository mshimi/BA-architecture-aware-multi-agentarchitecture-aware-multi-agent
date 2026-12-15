package com.example.demo.language;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

class LanguageViewTest {

    @Test
    void detailDerivesDescriptiveAttributesAndKeepsStoredState() {
        LanguageView.Detail detail = new LanguageView.Detail(Language.GERMAN, true, true, true, 1);

        // derived from the enum
        assertThat(detail.code()).isEqualTo(Language.GERMAN);
        assertThat(detail.nameEnglish()).isEqualTo("German");
        assertThat(detail.nameNative()).isEqualTo("Deutsch");
        assertThat(detail.locale()).isEqualTo("de-DE");
        assertThat(detail.flagEmoji()).isEqualTo("🇩🇪");
        assertThat(detail.direction()).isEqualTo("ltr");
        assertThat(detail.isRightToLeft()).isFalse();

        // persisted state carried by the record
        assertThat(detail.enabledForWeb()).isTrue();
        assertThat(detail.enabledForService()).isTrue();
        assertThat(detail.required()).isTrue();
        assertThat(detail.sortOrder()).isEqualTo(1);
    }
}
