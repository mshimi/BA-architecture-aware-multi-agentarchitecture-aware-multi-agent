package com.example.demo.catalog.internal.domain.excursion.classification;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatExceptionOfType;

import com.example.demo.catalog.internal.domain.excursion.Excursion;
import com.example.demo.catalog.internal.domain.excursion.ExcursionException;
import com.example.demo.catalog.internal.domain.excursion.ExcursionType;
import com.example.demo.catalog.internal.domain.excursion.SupplierInfo;
import com.example.demo.catalog.internal.domain.excursion.transfer.TransferRequirement;
import com.example.demo.language.Language;
import com.example.demo.shared.domain.i18n.Translated;
import com.example.demo.shared.domain.money.Currency;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.Test;

/**
 * The excursion's own info lines — {@link CustomInfoItem} invariants and the add / update / remove mechanics on
 * {@link ExcursionRefAssignments} through the aggregate. No Spring / DB.
 */
class CustomInfoItemsTest {

    private static Translated<String> en(String text) {
        return new Translated<>(Map.of(Language.ENGLISH, text));
    }

    private static Excursion newExcursion() {
        return Excursion.builder(en("Custom Lines"), ExcursionType.SHARED, TransferRequirement.OPTIONAL,
                        SupplierInfo.of(UUID.randomUUID()), Currency.EUR)
                .build();
    }

    // ── The value object ────────────────────────────────────────────────────────────────────────────

    @Test
    void mintsAnIdAndKeepsItAcrossReauthoring() {
        CustomInfoItem line = CustomInfoItem.create(InfoKind.INCLUSION, en("Lunch at the Nubian village"));
        CustomInfoItem edited = line.with(InfoKind.EXCLUSION, en("Lunch"));

        assertThat(line.id()).isNotNull();
        assertThat(edited.id()).isEqualTo(line.id());
        assertThat(edited.kind()).isEqualTo(InfoKind.EXCLUSION);
        assertThat(edited.text().get(Language.ENGLISH)).isEqualTo("Lunch");
    }

    @Test
    void refusesANoticeAndAnyOtherNonAuthorableKind() {
        assertThat(InfoKind.NOTICE.customAuthorable()).isFalse();
        assertThat(InfoKind.INCLUSION.customAuthorable()).isTrue();
        assertThat(InfoKind.EXCLUSION.customAuthorable()).isTrue();
        assertThat(InfoKind.WHAT_TO_BRING.customAuthorable()).isTrue();

        assertThatExceptionOfType(ExcursionException.InvalidContent.class)
                .isThrownBy(() -> CustomInfoItem.create(InfoKind.NOTICE, en("Bring your passport")))
                .withMessageContaining("notice");
    }

    @Test
    void requiresEnglishRejectsBlankAndCapsLength() {
        // No English at all
        assertThatExceptionOfType(ExcursionException.InvalidContent.class)
                .isThrownBy(() -> CustomInfoItem.create(InfoKind.INCLUSION,
                        new Translated<>(Map.of(Language.GERMAN, "Mittagessen"))))
                .withMessageContaining("English");
        // A blank translation in any language
        assertThatExceptionOfType(ExcursionException.InvalidContent.class)
                .isThrownBy(() -> CustomInfoItem.create(InfoKind.INCLUSION,
                        new Translated<>(Map.of(Language.ENGLISH, "Lunch", Language.GERMAN, "   "))))
                .withMessageContaining("blank");
        // Over the per-translation budget
        assertThatExceptionOfType(ExcursionException.InvalidContent.class)
                .isThrownBy(() -> CustomInfoItem.create(InfoKind.INCLUSION,
                        en("x".repeat(CustomInfoItem.MAX_LENGTH + 1))))
                .withMessageContaining(String.valueOf(CustomInfoItem.MAX_LENGTH));
        // Exactly the budget is fine
        assertThat(CustomInfoItem.create(InfoKind.INCLUSION, en("x".repeat(CustomInfoItem.MAX_LENGTH)))).isNotNull();
    }

    // ── Through the aggregate ───────────────────────────────────────────────────────────────────────

    @Test
    void addsUpdatesInPlaceAndRemovesByStableId() {
        Excursion excursion = newExcursion();

        CustomInfoItem first = excursion.addCustomInfoItem(InfoKind.INCLUSION, en("Lunch"));
        CustomInfoItem second = excursion.addCustomInfoItem(InfoKind.WHAT_TO_BRING, en("Sunscreen"));
        assertThat(excursion.customInfoItems()).containsExactly(first, second);

        CustomInfoItem updated = excursion.updateCustomInfoItem(first.id(), InfoKind.EXCLUSION, en("Drinks"));
        assertThat(updated.id()).isEqualTo(first.id());
        // Order is authoring order, kept across an update.
        assertThat(excursion.customInfoItems()).containsExactly(updated, second);

        excursion.removeCustomInfoItem(first.id());
        assertThat(excursion.customInfoItems()).containsExactly(second);
    }

    @Test
    void unknownIdIsNotFoundOnUpdateAndRemove() {
        Excursion excursion = newExcursion();
        UUID unknown = UUID.randomUUID();

        assertThatExceptionOfType(ExcursionException.CustomInfoItemNotFound.class)
                .isThrownBy(() -> excursion.updateCustomInfoItem(unknown, InfoKind.INCLUSION, en("Lunch")));
        assertThatExceptionOfType(ExcursionException.CustomInfoItemNotFound.class)
                .isThrownBy(() -> excursion.removeCustomInfoItem(unknown));
    }

    @Test
    void capsTheNumberOfCustomLines() {
        Excursion excursion = newExcursion();
        for (int i = 0; i < ExcursionRefAssignments.MAX_CUSTOM_INFO_ITEMS; i++) {
            excursion.addCustomInfoItem(InfoKind.INCLUSION, en("Line " + i));
        }
        assertThat(excursion.customInfoItems()).hasSize(ExcursionRefAssignments.MAX_CUSTOM_INFO_ITEMS);

        assertThatExceptionOfType(ExcursionException.InvalidContent.class)
                .isThrownBy(() -> excursion.addCustomInfoItem(InfoKind.INCLUSION, en("One too many")))
                .withMessageContaining(String.valueOf(ExcursionRefAssignments.MAX_CUSTOM_INFO_ITEMS));
    }

    @Test
    void customLinesAreNotAPublishRequirement() {
        Excursion excursion = newExcursion();
        var before = excursion.readinessReport().missing();
        excursion.addCustomInfoItem(InfoKind.INCLUSION, en("Lunch"));
        assertThat(excursion.readinessReport().missing()).isEqualTo(before);
    }

    @Test
    void readViewIsACopy() {
        Excursion excursion = newExcursion();
        excursion.addCustomInfoItem(InfoKind.INCLUSION, en("Lunch"));
        assertThatExceptionOfType(UnsupportedOperationException.class)
                .isThrownBy(() -> excursion.customInfoItems().clear());
    }
}
