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
 * The {@link SelectedTripCategories} band round-trips through the shared Jackson mapper as a polymorphic
 * {@link Section}: the {@code selectedTripCategories} discriminator selects the record, the header copy fills all 12
 * languages, and the pinned {@code categoryIds} survive in order. The default ships hidden with no pinned categories,
 * and the {@link SelectedTripCategories#MAX_CATEGORIES} cap is enforced.
 */
class SelectedTripCategoriesJsonTest {

    @Test
    void defaultsRoundTripHiddenWithHeaderInEveryLanguageAndNoPinnedCategories() {
        Section original = SelectedTripCategories.defaults();

        String json = SharedJsonMapper.INSTANCE.writeValueAsString(original);
        assertThat(json).contains("\"type\":\"selectedTripCategories\"");

        Section back = SharedJsonMapper.INSTANCE.readValue(json, Section.class);
        assertThat(back).isInstanceOf(SelectedTripCategories.class);
        SelectedTripCategories band = (SelectedTripCategories) back;

        assertThat(band.key()).isEqualTo("tripCategories");
        assertThat(band.visible()).isFalse();
        assertThat(band.categoryIds()).isEmpty();

        assertThat(band.eyebrow().raw()).hasSize(Language.values().length);
        assertThat(band.heading().raw()).hasSize(Language.values().length);
        assertThat(band.subheading().raw()).hasSize(Language.values().length);
        assertThat(band.heading().get(Language.ENGLISH)).isEqualTo("Turn your transfer into a trip");
    }

    @Test
    void pinnedCategoryIdsSurviveInOrder() {
        List<UUID> ids = List.of(UUID.randomUUID(), UUID.randomUUID(), UUID.randomUUID());
        SelectedTripCategories original = new SelectedTripCategories(SelectedTripCategories.KEY, true,
                SelectedTripCategories.defaults().eyebrow(), SelectedTripCategories.defaults().heading(),
                SelectedTripCategories.defaults().subheading(), ids);

        String json = SharedJsonMapper.INSTANCE.writeValueAsString(original);
        SelectedTripCategories back = (SelectedTripCategories) SharedJsonMapper.INSTANCE.readValue(json, Section.class);

        assertThat(back.visible()).isTrue();
        assertThat(back.categoryIds()).containsExactlyElementsOf(ids);
    }

    @Test
    void rejectsMoreThanTheMaximumCategories() {
        List<UUID> tooMany = IntStream.rangeClosed(0, SelectedTripCategories.MAX_CATEGORIES)
                .mapToObj(i -> UUID.randomUUID())
                .toList();

        assertThatThrownBy(() -> new SelectedTripCategories(SelectedTripCategories.KEY, true, null, null, null, tooMany))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("at most " + SelectedTripCategories.MAX_CATEGORIES);
    }
}
