package com.example.demo.catalog.internal.domain.excursion;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.example.demo.catalog.internal.domain.excursion.content.ContentEdit;
import com.example.demo.catalog.internal.domain.excursion.content.ItineraryStep;
import com.example.demo.catalog.internal.queries.views.ExcursionRow;
import com.example.demo.language.Language;
import com.example.demo.shared.domain.i18n.Translated;
import com.example.demo.shared.domain.money.Currency;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;
import org.junit.jupiter.api.Test;

/**
 * SEO batch 3's readiness rule on the aggregate: a locale can be approved for indexing only while its
 * translation is structurally complete; English is implied and never stored; and the derived ready set
 * ({@link ExcursionRow#readyLocaleCodes(Set, Set)}) silently demotes an approval whose translation later
 * broke, instead of serving it stale.
 */
class ExcursionLocaleApprovalTest {

    private static Translated<String> text(Language... languages) {
        return new Translated<>(Set.of(languages).stream().collect(Collectors.toMap(l -> l, l -> "x")));
    }

    /** An excursion whose content is structurally complete in exactly the given languages. */
    private static Excursion excursionCompleteIn(Language... languages) {
        Translated<String> t = text(languages);
        Excursion excursion = Excursion.builder(
                        text(Language.ENGLISH), ExcursionType.SHARED,
                        com.example.demo.catalog.internal.domain.excursion.transfer.TransferRequirement.UNAVAILABLE,
                        SupplierInfo.of(UUID.randomUUID()), Currency.EUR)
                .paxRange(new PaxRange(1, 8))
                .build();
        excursion.updateContent(new ContentEdit(t, t, t, null, null,
                List.of(t), List.of(new ItineraryStep.Texts(t, t))));
        return excursion;
    }

    @Test
    void approvesOnlyStructurallyCompleteLocalesAndDropsImpliedEnglish() {
        Excursion excursion = excursionCompleteIn(Language.ENGLISH, Language.GERMAN);

        excursion.approveLocales(Set.of(Language.ENGLISH, Language.GERMAN));

        assertThat(readyCodes(excursion)).containsExactly("en", "de");
    }

    @Test
    void refusesALocaleWhoseTranslationIsIncomplete() {
        Excursion excursion = excursionCompleteIn(Language.ENGLISH, Language.GERMAN);

        assertThatThrownBy(() -> excursion.approveLocales(Set.of(Language.FRENCH)))
                .isInstanceOf(ExcursionException.LocaleNotTranslated.class);
        assertThat(readyCodes(excursion)).containsExactly("en");
    }

    @Test
    void replacingWithAnEmptySetRevokesEverythingButEnglish() {
        Excursion excursion = excursionCompleteIn(Language.ENGLISH, Language.GERMAN);
        excursion.approveLocales(Set.of(Language.GERMAN));

        excursion.approveLocales(Set.of());

        assertThat(readyCodes(excursion)).containsExactly("en");
    }

    @Test
    void anApprovalWhoseTranslationLaterBreaksIsDemotedNotServed() {
        // approved while complete…
        Set<Language> complete = Set.of(Language.ENGLISH, Language.GERMAN);
        Set<Language> approved = Set.of(Language.GERMAN, Language.RUSSIAN);
        // …RUSSIAN was never complete, and the derived set must not carry it
        assertThat(ExcursionRow.readyLocaleCodes(complete, approved)).containsExactly("en", "de");
        // a later edit that breaks German demotes it too, approval untouched
        assertThat(ExcursionRow.readyLocaleCodes(Set.of(Language.ENGLISH), approved)).containsExactly("en");
        // null-safety: a legacy row with no approval column yet reads as English-only
        assertThat(ExcursionRow.readyLocaleCodes(null, null)).containsExactly("en");
    }

    private static List<String> readyCodes(Excursion excursion) {
        // the aggregate stores approvals; the derived ready set is the read-side rule
        return ExcursionRow.readyLocaleCodes(
                excursion.completedContentLanguages(), excursion.approvedLocales());
    }
}
