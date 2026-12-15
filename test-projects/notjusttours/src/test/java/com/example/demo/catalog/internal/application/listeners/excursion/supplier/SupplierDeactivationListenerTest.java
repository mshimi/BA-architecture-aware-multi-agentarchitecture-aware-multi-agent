package com.example.demo.catalog.internal.application.listeners.excursion.supplier;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.example.demo.catalog.internal.application.usecases.excursion.publication.AutoUnpublishExcursionUseCase;
import com.example.demo.catalog.internal.domain.excursion.ExcursionRepository;
import com.example.demo.supplier.ServiceType;
import com.example.demo.supplier.SupplierEvent;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;

/**
 * Unit test for {@link SupplierDeactivationListener}: a supplier that is suspended, deactivated, or loses the
 * excursions service has its published excursions unpublished (with the matching reason); other supplier changes
 * (or removal of a different service) leave excursions alone.
 */
class SupplierDeactivationListenerTest {

    private final ExcursionRepository excursions = mock(ExcursionRepository.class);
    private final AutoUnpublishExcursionUseCase autoUnpublish = mock(AutoUnpublishExcursionUseCase.class);
    private final SupplierDeactivationListener listener =
            new SupplierDeactivationListener(excursions, autoUnpublish);

    private final UUID supplierId = UUID.randomUUID();
    private final UUID excA = UUID.randomUUID();
    private final UUID excB = UUID.randomUUID();

    @Test
    void suspensionUnpublishesEveryPublishedExcursion() {
        when(excursions.findPublishedIdsBySupplier(supplierId)).thenReturn(List.of(excA, excB));

        listener.on(new SupplierEvent.Suspended(supplierId, "on hold"));

        verify(autoUnpublish).execute(new AutoUnpublishExcursionUseCase.Command(excA, "Supplier suspended"));
        verify(autoUnpublish).execute(new AutoUnpublishExcursionUseCase.Command(excB, "Supplier suspended"));
    }

    @Test
    void deactivationUnpublishesWithItsOwnReason() {
        when(excursions.findPublishedIdsBySupplier(supplierId)).thenReturn(List.of(excA));

        listener.on(new SupplierEvent.Deactivated(supplierId));

        verify(autoUnpublish).execute(new AutoUnpublishExcursionUseCase.Command(excA, "Supplier deactivated"));
    }

    @Test
    void removingTheExcursionsServiceUnpublishes() {
        when(excursions.findPublishedIdsBySupplier(supplierId)).thenReturn(List.of(excA));

        listener.on(new SupplierEvent.ServiceRemoved(supplierId, ServiceType.EXCURSIONS));

        verify(autoUnpublish).execute(
                new AutoUnpublishExcursionUseCase.Command(excA, "Supplier no longer offers excursions"));
    }

    @Test
    void removingADifferentServiceLeavesExcursionsAlone() {
        listener.on(new SupplierEvent.ServiceRemoved(supplierId, ServiceType.TRANSFERS));

        verify(excursions, never()).findPublishedIdsBySupplier(any());
        verify(autoUnpublish, never()).execute(any());
    }
}
