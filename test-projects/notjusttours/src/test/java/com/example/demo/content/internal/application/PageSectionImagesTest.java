package com.example.demo.content.internal.application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.example.demo.content.internal.domain.pages.Section;
import com.example.demo.content.internal.domain.pages.homepage.Hero;
import com.example.demo.content.internal.domain.pages.homepage.Services;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;

/** The generic image-slot editor places / clears an image id at any addressed slot and reports the replaced id. */
class PageSectionImagesTest {

    private static final List<Section> HOME = List.of(Hero.defaults(), Services.defaults());

    @Test
    void setsThenReplacesThenClearsTheHeroBackground() {
        UUID first = UUID.randomUUID();
        UUID second = UUID.randomUUID();

        PageSectionImages.Edit set = PageSectionImages.setImage(HOME, "hero", "background", first);
        assertThat(((Hero) set.sections().get(0)).background().id()).isEqualTo(first);
        assertThat(set.previousMediaId()).isNull(); // the default hero has no background

        PageSectionImages.Edit replaced = PageSectionImages.setImage(set.sections(), "hero", "background", second);
        assertThat(((Hero) replaced.sections().get(0)).background().id()).isEqualTo(second);
        assertThat(replaced.previousMediaId()).isEqualTo(first); // reports the id it displaced, so it can be deleted

        PageSectionImages.Edit cleared = PageSectionImages.clearImage(replaced.sections(), "hero", "background");
        assertThat(((Hero) cleared.sections().get(0)).background()).isNull();
        assertThat(cleared.previousMediaId()).isEqualTo(second);
    }

    @Test
    void setsAServiceCardBackgroundByIndexLeavingOthersUntouched() {
        UUID media = UUID.randomUUID();

        PageSectionImages.Edit set = PageSectionImages.setImage(HOME, "services", "cards/1/background", media);
        Services services = (Services) set.sections().get(1);

        assertThat(services.cards().get(1).background().id()).isEqualTo(media);
        assertThat(services.cards().get(0).background()).isNull();
        assertThat(services.cards().get(2).background()).isNull();
    }

    @Test
    void rejectsAnUnknownSectionOrPath() {
        assertThatThrownBy(() -> PageSectionImages.setImage(HOME, "nope", "background", UUID.randomUUID()))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> PageSectionImages.setImage(HOME, "hero", "cards/0/background", UUID.randomUUID()))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> PageSectionImages.setImage(HOME, "services", "cards/99/background", UUID.randomUUID()))
                .isInstanceOf(IllegalArgumentException.class);
    }
}
