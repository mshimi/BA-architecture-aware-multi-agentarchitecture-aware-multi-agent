package com.example.demo.excursionref.internal.domain.reviewpoint;

import static org.assertj.core.api.Assertions.assertThat;

import com.example.demo.language.Language;
import com.example.demo.shared.domain.i18n.Translated;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;

/**
 * PATCH semantics of {@link ReviewPoint#update}: an omitted ({@code null}) icon keeps the current one —
 * previously a label-only update silently cleared it — while a blank string clears explicitly.
 */
class ReviewPointTest {

    private static Translated<String> text(String value) {
        return new Translated<>(Map.of(Language.ENGLISH, value));
    }

    private static ReviewPoint point() {
        return ReviewPoint.register(text("Guide"), "guide", "star", 0, "admin");
    }

    private static String icon(ReviewPoint target) {
        return (String) ReflectionTestUtils.getField(target, "iconKey");
    }

    @Test
    void labelOnlyUpdateKeepsTheIcon() {
        ReviewPoint reviewPoint = point();

        reviewPoint.update(text("Tour guide"), null);

        assertThat(icon(reviewPoint)).isEqualTo("star");
    }

    @Test
    void blankIconClearsExplicitly() {
        ReviewPoint reviewPoint = point();

        reviewPoint.update(text("Tour guide"), "  ");

        assertThat(icon(reviewPoint)).isNull();
    }

    @Test
    void newIconReplaces() {
        ReviewPoint reviewPoint = point();

        reviewPoint.update(text("Tour guide"), " medal ");

        assertThat(icon(reviewPoint)).isEqualTo("medal");
    }
}
