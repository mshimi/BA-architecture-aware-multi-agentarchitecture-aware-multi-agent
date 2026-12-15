package com.example.demo.catalog.internal.application.listeners.excursion.referance;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.example.demo.catalog.internal.application.usecases.excursion.classification.UnassignExcursionRefUseCase;
import com.example.demo.catalog.internal.domain.excursion.ExcursionRepository;
import com.example.demo.catalog.internal.external.ExcursionRefGateway;
import com.example.demo.excursionref.ExcursionRefEvent;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.Test;

/**
 * Unit test for {@link ExcursionRefDeactivationListener}: a deactivated reference is stripped from every
 * excursion that uses it; a still-active reference (a rename / re-activation) is left alone, and the excursion
 * lookup is not even run. The current {@code active()} is re-read through the {@link ExcursionRefGateway}.
 */
class ExcursionRefDeactivationListenerTest {

    private final ExcursionRefGateway references = mock(ExcursionRefGateway.class);
    private final ExcursionRepository excursions = mock(ExcursionRepository.class);
    private final UnassignExcursionRefUseCase unassign = mock(UnassignExcursionRefUseCase.class);
    private final ExcursionRefDeactivationListener listener =
            new ExcursionRefDeactivationListener(references, excursions, unassign);

    private final UUID categoryId = UUID.randomUUID();

    @Test
    void deactivatedCategoryIsStrippedFromEveryExcursionUsingIt() {
        UUID excA = UUID.randomUUID();
        UUID excB = UUID.randomUUID();
        when(references.categoryActive(categoryId)).thenReturn(Optional.of(false));
        when(excursions.findIdsWithCategory(categoryId)).thenReturn(List.of(excA, excB));

        listener.on(new ExcursionRefEvent.CategoryStateChanged(categoryId));

        verify(unassign).execute(new UnassignExcursionRefUseCase.Command(
                excA, UnassignExcursionRefUseCase.RefKind.CATEGORY, categoryId));
        verify(unassign).execute(new UnassignExcursionRefUseCase.Command(
                excB, UnassignExcursionRefUseCase.RefKind.CATEGORY, categoryId));
    }

    @Test
    void aStillActiveCategoryIsLeftAlone() {
        when(references.categoryActive(categoryId)).thenReturn(Optional.of(true));

        listener.on(new ExcursionRefEvent.CategoryStateChanged(categoryId));

        verify(excursions, never()).findIdsWithCategory(any());
        verify(unassign, never()).execute(any());
    }

    @Test
    void aVanishedCategoryIsLeftAlone() {
        when(references.categoryActive(categoryId)).thenReturn(Optional.empty());

        listener.on(new ExcursionRefEvent.CategoryStateChanged(categoryId));

        verify(excursions, never()).findIdsWithCategory(any());
        verify(unassign, never()).execute(any());
    }
}
