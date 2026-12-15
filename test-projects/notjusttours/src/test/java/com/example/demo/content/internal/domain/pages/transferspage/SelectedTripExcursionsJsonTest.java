package com.example.demo.content.internal.domain.pages.transferspage;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.example.demo.content.internal.domain.pages.Section;
import com.example.demo.language.Language;
import com.example.demo.shared.infrastructure.SharedJsonMapper;
import java.util.List;
import java.util.UUID;
import java.util.stream.IntStream;
import org.junit.jupiter.api.Test;

/**
 * The {@link SelectedTripExcursions} rail round-trips through the shared Jackson mapper as a polymorphic
 * {@link Section}: the {@code selectedTripExcursions} discriminator selects the record, the city-tour header copy
 * fills all 12 languages, and the pinned {@code categoryIds} survive in order. The default ships hidden with no
 * pinned categories, and the {@link SelectedTripExcursions#MAX_CATEGORIES} cap is enforced.
 */
class SelectedTripExcursionsJsonTest {

    @Test
    void defaultsRoundTripHiddenWithCityTourHeaderInEveryLanguageAndNoPinnedCategories() {
        Section original = SelectedTripExcursions.defaults();

        String json = SharedJsonMapper.INSTANCE.writeValueAsString(original);
        assertThat(json).contains("\"type\":\"selectedTripExcursions\"");

        Section back = SharedJsonMapper.INSTANCE.readValue(json, Section.class);
        assertThat(back).isInstanceOf(SelectedTripExcursions.class);
        SelectedTripExcursions rail = (SelectedTripExcursions) back;

        assertThat(rail.key()).isEqualTo("tripExcursions");
        assertThat(rail.visible()).isFalse();
        assertThat(rail.categoryIds()).isEmpty();

        assertThat(rail.eyebrow().raw()).hasSize(Language.values().length);
        assertThat(rail.heading().raw()).hasSize(Language.values().length);
        assertThat(rail.subheading().raw()).hasSize(Language.values().length);
        assertThat(rail.eyebrow().get(Language.ENGLISH)).isEqualTo("City tours");
        assertThat(rail.heading().get(Language.ENGLISH)).isEqualTo("Make a day of it in the city");
    }

    @Test
    void pinnedCategoryIdsSurviveInOrder() {
        List<UUID> ids = List.of(UUID.randomUUID(), UUID.randomUUID(), UUID.randomUUID());
        SelectedTripExcursions original = new SelectedTripExcursions(SelectedTripExcursions.KEY, true,
                SelectedTripExcursions.defaults().eyebrow(), SelectedTripExcursions.defaults().heading(),
                SelectedTripExcursions.defaults().subheading(), SelectedTripExcursions.defaults().viewAllLabel(), ids);

        String json = SharedJsonMapper.INSTANCE.writeValueAsString(original);
        SelectedTripExcursions back = (SelectedTripExcursions) SharedJsonMapper.INSTANCE.readValue(json, Section.class);

        assertThat(back.visible()).isTrue();
        assertThat(back.categoryIds()).containsExactlyElementsOf(ids);
    }

    @Test
    void rejectsMoreThanTheMaximumCategories() {
        List<UUID> tooMany = IntStream.rangeClosed(0, SelectedTripExcursions.MAX_CATEGORIES)
                .mapToObj(i -> UUID.randomUUID())
                .toList();

        assertThatThrownBy(
                () -> new SelectedTripExcursions(SelectedTripExcursions.KEY, true, null, null, null, null, tooMany))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("at most " + SelectedTripExcursions.MAX_CATEGORIES);
    }
}
