package com.example.demo.catalog.internal.application.listeners.excursion.transferareas;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.example.demo.catalog.internal.application.usecases.excursion.transfer.UnassignAreaTransferUseCase;
import com.example.demo.catalog.internal.domain.excursion.ExcursionRepository;
import com.example.demo.catalog.internal.external.GeographyGateway;
import com.example.demo.geography.GeographyEvent;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.Test;

/**
 * Unit test for {@link TransferAreaDeactivationListener}: a deactivated area has its per-area transfer rule
 * stripped from every excursion using it; a still-active area (a rename / re-activation) is left alone, and the
 * excursion lookup is not even run. The current {@code active()} is re-read through the {@link GeographyGateway}.
 */
class TransferAreaDeactivationListenerTest {

    private final GeographyGateway geography = mock(GeographyGateway.class);
    private final ExcursionRepository excursions = mock(ExcursionRepository.class);
    private final UnassignAreaTransferUseCase unassign = mock(UnassignAreaTransferUseCase.class);
    private final TransferAreaDeactivationListener listener =
            new TransferAreaDeactivationListener(geography, excursions, unassign);

    private final UUID areaId = UUID.randomUUID();

    @Test
    void deactivatedAreaIsStrippedFromEveryExcursionUsingIt() {
        UUID excA = UUID.randomUUID();
        UUID excB = UUID.randomUUID();
        when(geography.areaActive(areaId)).thenReturn(Optional.of(false));
        when(excursions.findIdsWithTransferArea(areaId)).thenReturn(List.of(excA, excB));

        listener.on(new GeographyEvent.AreaStateChanged(areaId));

        verify(unassign).execute(new UnassignAreaTransferUseCase.Command(excA, null, areaId));
        verify(unassign).execute(new UnassignAreaTransferUseCase.Command(excB, null, areaId));
    }

    @Test
    void aStillActiveAreaIsLeftAlone() {
        when(geography.areaActive(areaId)).thenReturn(Optional.of(true));

        listener.on(new GeographyEvent.AreaStateChanged(areaId));

        verify(excursions, never()).findIdsWithTransferArea(any());
        verify(unassign, never()).execute(any());
    }

    @Test
    void aVanishedAreaIsLeftAlone() {
        when(geography.areaActive(areaId)).thenReturn(Optional.empty());

        listener.on(new GeographyEvent.AreaStateChanged(areaId));

        verify(excursions, never()).findIdsWithTransferArea(any());
        verify(unassign, never()).execute(any());
    }
}
