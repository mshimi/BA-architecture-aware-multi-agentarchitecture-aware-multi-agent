package com.example.demo.catalog.internal.domain.excursion.content;

import static org.assertj.core.api.Assertions.assertThat;

import com.example.demo.language.Language;
import com.example.demo.shared.domain.i18n.Translated;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.junit.jupiter.api.Test;

/**
 * The {@code contentLanguages} rule ({@link ExcursionContent#completedLanguages()}): a language counts only when
 * the title and every <em>required</em> field (short + long description, highlights, itinerary) carry it; an
 * absent or empty required field collapses the set to empty. The meeting point is optional — it restricts only
 * when present.
 */
class ExcursionContentLanguagesTest {

    private static Translated<String> text(Language... languages) {
        return new Translated<>(Set.of(languages).stream()
                .collect(java.util.stream.Collectors.toMap(l -> l, l -> "x")));
    }

    private static ContentEdit fullContent(Translated<String> everyField) {
        return new ContentEdit(everyField, everyField, everyField, null, null,
                List.of(everyField), List.of(new ItineraryStep.Texts(everyField, everyField)));
    }

    @Test
    void allRequiredFieldsPresentInEveryLanguage() {
        ExcursionContent content = ExcursionContent.apply(null, fullContent(text(Language.ENGLISH, Language.GERMAN)));
        assertThat(content.completedLanguages().languages())
                .containsExactlyInAnyOrder(Language.ENGLISH, Language.GERMAN);
    }

    @Test
    void anAbsentRequiredFieldCollapsesToEmpty() {
        // only the title is set — short/long descriptions, highlights and itinerary are absent
        ExcursionContent content = ExcursionContent.apply(null, ContentEdit.ofTitle(text(Language.ENGLISH, Language.GERMAN)));
        assertThat(content.completedLanguages().languages()).isEmpty();
    }

    @Test
    void anEmptyHighlightsListCollapsesToEmpty() {
        ContentEdit edit = new ContentEdit(
                text(Language.ENGLISH, Language.GERMAN), text(Language.ENGLISH, Language.GERMAN),
                text(Language.ENGLISH, Language.GERMAN), null, null,
                List.of(), // required, but empty → no complete language
                List.of(new ItineraryStep.Texts(text(Language.ENGLISH, Language.GERMAN), text(Language.ENGLISH, Language.GERMAN))));
        ExcursionContent content = ExcursionContent.apply(null, edit);
        assertThat(content.completedLanguages().languages()).isEmpty();
    }

    @Test
    void meetingPointIsOptionalWhenAbsentButRestrictsWhenPresent() {
        Translated<String> enDe = text(Language.ENGLISH, Language.GERMAN);

        // absent meeting point does not reduce the set
        ExcursionContent withoutMp = ExcursionContent.apply(null, fullContent(enDe));
        assertThat(withoutMp.completedLanguages().languages())
                .containsExactlyInAnyOrder(Language.ENGLISH, Language.GERMAN);

        // a meeting point present only in English narrows the set to English
        ContentEdit withMp = new ContentEdit(enDe, enDe, enDe,
                text(Language.ENGLISH), "Marina gate 3",
                List.of(enDe), List.of(new ItineraryStep.Texts(enDe, enDe)));
        ExcursionContent content = ExcursionContent.apply(null, withMp);
        assertThat(content.completedLanguages().languages()).containsExactly(Language.ENGLISH);
    }
}
