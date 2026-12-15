package com.example.demo.excursionref.internal.domain.bookingfield;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatIllegalArgumentException;

import com.example.demo.excursionref.BookingFieldType;
import com.example.demo.excursionref.PrefillSource;
import com.example.demo.language.Language;
import com.example.demo.shared.domain.i18n.Translated;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;

/**
 * PATCH semantics of the two update groups: an omitted ({@code null}) companion keeps its current value —
 * previously it silently erased it (data loss answered with a 204) — while an explicit empty value clears,
 * and configurations that would leave a SELECT without options are rejected instead of applied.
 */
class BookingFieldTest {

    private static Translated<String> text(String value) {
        return new Translated<>(Map.of(Language.ENGLISH, value));
    }

    private static BookingField selectField() {
        return BookingField.register("shoe-size", BookingFieldType.SELECT, List.of("36", "37", "38"),
                text("Shoe size"), text("Pick your size"), text("EU sizes"), PrefillSource.NONE, 0, "admin");
    }

    @SuppressWarnings("unchecked")
    private static <T> T field(BookingField target, String name) {
        return (T) ReflectionTestUtils.getField(target, name);
    }

    @Test
    void selectWithoutOptionsIsRejectedAtRegistration() {
        // D2: registration used to accept a SELECT with zero options — an unusable empty dropdown at
        // checkout — while configure() already rejected the same state. Both paths now agree.
        assertThatIllegalArgumentException()
                .isThrownBy(() -> BookingField.register("shoe-size", BookingFieldType.SELECT, null,
                        text("Shoe size"), null, null, null, 0, "admin"))
                .withMessageContaining("at least one option");

        assertThatIllegalArgumentException()
                .isThrownBy(() -> BookingField.register("shoe-size", BookingFieldType.SELECT, List.of("  ", ""),
                        text("Shoe size"), null, null, null, 0, "admin"))
                .withMessageContaining("at least one option");
    }

    @Test
    void changeSortOrderRepositionsAndNoOpsWhenUnchanged() {
        BookingField field = selectField();

        field.changeSortOrder(7);
        assertThat((int) field(field, "sortOrder")).isEqualTo(7);

        field.changeSortOrder(7); // unchanged — no-op
        assertThat((int) field(field, "sortOrder")).isEqualTo(7);
    }

    @Test
    void updateContentKeepsOmittedCompanions() {
        BookingField field = selectField();

        field.updateContent(text("Shoe size (EU)"), null, null, null);

        assertThat(((Translated<String>) field(field, "placeholder")).get(Language.ENGLISH))
                .isEqualTo("Pick your size");
        assertThat(((Translated<String>) field(field, "helpText")).get(Language.ENGLISH)).isEqualTo("EU sizes");
        assertThat((PrefillSource) field(field, "prefillSource")).isEqualTo(PrefillSource.NONE);
    }

    @Test
    void updateContentClearsOnExplicitEmpty() {
        BookingField field = selectField();

        field.updateContent(text("Shoe size"), new Translated<>(Map.of()), new Translated<>(Map.of()), null);

        assertThat((Object) field(field, "placeholder")).isNull();
        assertThat((Object) field(field, "helpText")).isNull();
    }

    @Test
    void configureKeepsOptionsWhenTypeUnchangedAndOptionsOmitted() {
        BookingField field = selectField();

        field.configure(BookingFieldType.SELECT, null);

        assertThat((List<String>) field(field, "selectOptions")).containsExactly("36", "37", "38");
    }

    @Test
    void configureRejectsSwitchingToSelectWithoutOptions() {
        BookingField field = BookingField.register("name", BookingFieldType.TEXT, null,
                text("Name"), null, null, null, 0, "admin");

        assertThatIllegalArgumentException()
                .isThrownBy(() -> field.configure(BookingFieldType.SELECT, null))
                .withMessageContaining("required when changing the type");
    }

    @Test
    void configureRejectsAnExplicitlyEmptyOptionList() {
        BookingField field = selectField();

        assertThatIllegalArgumentException()
                .isThrownBy(() -> field.configure(BookingFieldType.SELECT, List.of("  ")))
                .withMessageContaining("at least one option");
    }

    @Test
    void configureToANonOptionTypeDropsTheOptions() {
        BookingField field = selectField();

        field.configure(BookingFieldType.TEXT, null);

        assertThat((List<String>) field(field, "selectOptions")).isEmpty();
    }
}
