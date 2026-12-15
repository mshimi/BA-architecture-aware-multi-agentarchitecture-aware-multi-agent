package com.example.demo.catalog.internal.domain.excursion.classification;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatExceptionOfType;

import com.example.demo.catalog.internal.domain.excursion.ExcursionException;
import com.example.demo.language.Language;
import com.example.demo.shared.domain.i18n.Translated;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.Test;

/**
 * The excursion's OWN display order over its assigned refs: a permutation of exactly the assigned set, pruned when
 * something is unassigned, forgotten on reset — and, for the info block, one flat list over shared AND custom ids.
 */
class ExcursionRefAssignmentsOrderTest {

    private static Translated<String> en(String text) {
        return new Translated<>(Map.of(Language.ENGLISH, text));
    }

    private final UUID a = UUID.randomUUID();
    private final UUID b = UUID.randomUUID();
    private final UUID c = UUID.randomUUID();

    private static ExcursionRefAssignments withCategories(UUID... ids) {
        ExcursionRefAssignments refs = ExcursionRefAssignments.empty();
        refs.apply(new ClassificationEdit(Set.of(ids), null, null, null, null, null));
        return refs;
    }

    @Test
    void anArrangementIsAPermutationOfTheAssignedSetAndNothingElse() {
        ExcursionRefAssignments refs = withCategories(a, b, c);
        assertThat(refs.categoryOrder()).isEmpty(); // follows the global order until arranged

        refs.reorderCategories(List.of(c, a, b));
        assertThat(refs.categoryOrder()).containsExactly(c, a, b);

        assertThatExceptionOfType(ExcursionException.InvalidReorder.class)
                .isThrownBy(() -> refs.reorderCategories(List.of(c, a)))
                .withMessageContaining("missing [" + b + "]");
        UUID stranger = UUID.randomUUID();
        assertThatExceptionOfType(ExcursionException.InvalidReorder.class)
                .isThrownBy(() -> refs.reorderCategories(List.of(c, a, b, stranger)))
                .withMessageContaining("not assigned [" + stranger + "]");
        assertThatExceptionOfType(ExcursionException.InvalidReorder.class)
                .isThrownBy(() -> refs.reorderCategories(List.of(c, a, b, a)))
                .withMessageContaining("duplicated [" + a + "]");
        assertThatExceptionOfType(ExcursionException.InvalidReorder.class)
                .isThrownBy(() -> refs.reorderCategories(Arrays.asList(c, a, null)))
                .withMessageContaining("null");
        assertThatExceptionOfType(ExcursionException.InvalidReorder.class)
                .isThrownBy(() -> refs.reorderCategories(null));
        // a refused arrangement leaves the standing one alone
        assertThat(refs.categoryOrder()).containsExactly(c, a, b);
    }

    @Test
    void unassigningAndReplacingPruneTheArrangementResetForgetsIt() {
        ExcursionRefAssignments refs = withCategories(a, b, c);
        refs.reorderCategories(List.of(c, a, b));

        refs.unassignCategory(a);
        assertThat(refs.categoryOrder()).containsExactly(c, b);

        // a wholesale replace keeps only what is still assigned — a newly assigned id is NOT written into the order
        // (the read side appends it after the arranged ones); the next arrangement absorbs it
        UUID d = UUID.randomUUID();
        refs.apply(new ClassificationEdit(Set.of(b, d), null, null, null, null, null));
        assertThat(refs.categoryOrder()).containsExactly(b);
        assertThatExceptionOfType(ExcursionException.InvalidReorder.class)
                .isThrownBy(() -> refs.reorderCategories(List.of(b)));
        assertThatCode(() -> refs.reorderCategories(List.of(d, b))).doesNotThrowAnyException();

        refs.resetCategoryOrder();
        assertThat(refs.categoryOrder()).isEmpty();
        assertThatCode(refs::resetCategoryOrder).doesNotThrowAnyException(); // idempotent
    }

    @Test
    void theInfoBlockIsArrangedOverSharedAndCustomIdsTogether() {
        ExcursionRefAssignments refs = ExcursionRefAssignments.empty();
        refs.apply(new ClassificationEdit(null, null, Set.of(a, b), null, null, null));
        CustomInfoItem line = refs.addCustomInfoItem(InfoKind.INCLUSION, en("A cold towel"));

        // shared ids alone are not the whole block
        assertThatExceptionOfType(ExcursionException.InvalidReorder.class)
                .isThrownBy(() -> refs.reorderInfoItems(List.of(b, a)))
                .withMessageContaining("missing [" + line.id() + "]");
        refs.reorderInfoItems(List.of(line.id(), b, a));
        assertThat(refs.infoItemOrder()).containsExactly(line.id(), b, a);

        // removing the custom line prunes it; the shared half's replace prunes too
        refs.removeCustomInfoItem(line.id());
        assertThat(refs.infoItemOrder()).containsExactly(b, a);
        refs.apply(new ClassificationEdit(null, null, Set.of(a), null, null, null));
        assertThat(refs.infoItemOrder()).containsExactly(a);
        refs.unassignInfoItem(a);
        assertThat(refs.infoItemOrder()).isEmpty();
    }

    @Test
    void reviewPointsBehaveTheSameWay() {
        ExcursionRefAssignments refs = ExcursionRefAssignments.empty();
        refs.apply(new ClassificationEdit(null, null, null, Set.of(a, b), null, null));
        refs.reorderReviewPoints(List.of(b, a));
        assertThat(refs.reviewPointOrder()).containsExactly(b, a);
        refs.unassignReviewPoint(b);
        assertThat(refs.reviewPointOrder()).containsExactly(a);
        refs.resetReviewPointOrder();
        assertThat(refs.reviewPointOrder()).isEmpty();
    }
}
