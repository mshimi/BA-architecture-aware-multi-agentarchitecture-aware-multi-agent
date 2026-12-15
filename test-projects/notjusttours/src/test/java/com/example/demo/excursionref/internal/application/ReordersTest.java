package com.example.demo.excursionref.internal.application;

import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.example.demo.excursionref.ExcursionRefException;
import java.util.Arrays;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.Test;

/** The permutation rule behind every bulk reorder — the message names exactly what is wrong. */
class ReordersTest {

    private final UUID a = UUID.randomUUID();
    private final UUID b = UUID.randomUUID();
    private final UUID c = UUID.randomUUID();

    @Test
    void aPermutationOfTheWholeListPasses() {
        assertThatCode(() -> Reorders.requireComplete("category", List.of(c, a, b), Set.of(a, b, c)))
                .doesNotThrowAnyException();
        assertThatCode(() -> Reorders.requireComplete("category", List.of(), Set.of()))
                .doesNotThrowAnyException();
    }

    @Test
    void aSubsetIsMissingSomething() {
        assertThatThrownBy(() -> Reorders.requireComplete("category", List.of(a, b), Set.of(a, b, c)))
                .isInstanceOf(ExcursionRefException.InvalidReorder.class)
                .hasMessageContaining("expected 3 ids, got 2")
                .hasMessageContaining("missing [" + c + "]");
    }

    @Test
    void anUnknownIdAndADuplicateAreBothNamed() {
        UUID stranger = UUID.randomUUID();
        assertThatThrownBy(() -> Reorders.requireComplete("review point", List.of(a, b, c, stranger), Set.of(a, b, c)))
                .isInstanceOf(ExcursionRefException.InvalidReorder.class)
                .hasMessageContaining("unknown [" + stranger + "]");
        assertThatThrownBy(() -> Reorders.requireComplete("review point", List.of(a, b, c, a), Set.of(a, b, c)))
                .isInstanceOf(ExcursionRefException.InvalidReorder.class)
                .hasMessageContaining("duplicated [" + a + "]");
    }

    @Test
    void nullsAreRefusedNotSwallowed() {
        assertThatThrownBy(() -> Reorders.requireComplete("category", null, Set.of(a)))
                .isInstanceOf(ExcursionRefException.InvalidReorder.class);
        assertThatThrownBy(() -> Reorders.requireComplete("category", Arrays.asList(a, null), Set.of(a)))
                .isInstanceOf(ExcursionRefException.InvalidReorder.class)
                .hasMessageContaining("null");
    }
}
