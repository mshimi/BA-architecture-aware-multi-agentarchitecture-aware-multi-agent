package com.example.demo.markup.internal.application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatExceptionOfType;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.example.demo.markup.MarkupEvent;
import com.example.demo.markup.MarkupException;
import com.example.demo.markup.MarkupUseCase.CreateMarkup;
import com.example.demo.markup.MarkupUseCase.DeactivateMarkup;
import com.example.demo.markup.internal.domain.Markup;
import com.example.demo.markup.internal.domain.MarkupRepository;
import com.example.demo.supplier.ServiceType;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.context.ApplicationEventPublisher;

/** Unit tests for the markup write handler: scope conflict / replacement, windows, deactivation, validation. */
@ExtendWith(MockitoExtension.class)
class MarkupHandlerTest {

    private static final UUID SUPPLIER = UUID.randomUUID();
    private static final UUID ADMIN = UUID.randomUUID();

    @Mock
    MarkupRepository repository;
    @Mock
    ApplicationEventPublisher events;

    private MarkupHandler handler() {
        return new MarkupHandler(repository, events);
    }

    private static CreateMarkup create(boolean replaceExisting, String percent) {
        return create(replaceExisting, percent, null, null);
    }

    private static CreateMarkup create(boolean replaceExisting, String percent, Instant from, Instant until) {
        return new CreateMarkup(ServiceType.EXCURSIONS, null, SUPPLIER, new BigDecimal(percent), "note",
                from, until, ADMIN, replaceExisting);
    }

    private static Markup existingRow(String percent) {
        return Markup.create(ServiceType.EXCURSIONS, null, SUPPLIER, new BigDecimal(percent), null,
                null, null, ADMIN);
    }

    @Test
    void createInsertsAndPublishesWhenScopeIsFree() {
        when(repository.findActiveOverlappingAtScope(any(), any(), any(), any(), any())).thenReturn(List.of());
        when(repository.save(any())).thenAnswer(inv -> inv.getArgument(0));

        UUID id = handler().create(create(false, "25"));

        assertThat(id).isNotNull();
        verify(repository).save(any(Markup.class));
        verify(events).publishEvent(any(MarkupEvent.Changed.class));
    }

    @Test
    void createWithoutReplaceConflictsOnAnOccupiedScopeCarryingTheBlockingRow() {
        Markup existing = existingRow("10");
        when(repository.findActiveOverlappingAtScope(any(), any(), any(), any(), any()))
                .thenReturn(List.of(existing));

        assertThatExceptionOfType(MarkupException.ScopeConflict.class)
                .isThrownBy(() -> handler().create(create(false, "25")))
                .satisfies(conflict -> {
                    assertThat(conflict.existingId()).isEqualTo(existing.id());
                    assertThat(conflict.existingPercentage()).isEqualByComparingTo("10");
                });
        verify(repository, never()).save(any());
        verify(events, never()).publishEvent(any());
    }

    @Test
    void createWithReplaceDeactivatesEveryOverlappingRowAndInsertsTheNew() {
        Markup first = existingRow("10");
        Markup second = existingRow("12");
        when(repository.findActiveOverlappingAtScope(any(), any(), any(), any(), any()))
                .thenReturn(List.of(first, second));
        when(repository.save(any())).thenAnswer(inv -> inv.getArgument(0));

        handler().create(create(true, "25"));

        assertThat(first.isActive()).isFalse();
        assertThat(second.isActive()).isFalse();
        verify(repository, org.mockito.Mockito.times(3)).save(any(Markup.class)); // 2 deactivations + insert
        verify(events).publishEvent(any(MarkupEvent.Changed.class));
    }

    @Test
    void aNegativePercentageIsRejected() {
        assertThatExceptionOfType(MarkupException.InvalidPercentage.class)
                .isThrownBy(() -> handler().create(create(false, "-1")));
    }

    @Test
    void anOverCapPercentageIsRejected() {
        // F2: 5000 is a fat-fingered 50.00, not a 50x selling price.
        assertThatExceptionOfType(MarkupException.InvalidPercentage.class)
                .isThrownBy(() -> handler().create(create(false, "5000")));
    }

    @Test
    void aPercentageFinerThanTwoDecimalsIsRejected() {
        // F2: numeric(38,2) would silently round 12.345 — the stored rule must match the acknowledged one.
        assertThatExceptionOfType(MarkupException.InvalidPercentage.class)
                .isThrownBy(() -> handler().create(create(false, "12.345")));
    }

    @Test
    void twoDecimalsWithTrailingZerosAreAccepted() {
        when(repository.findActiveOverlappingAtScope(any(), any(), any(), any(), any())).thenReturn(List.of());
        when(repository.save(any())).thenAnswer(inv -> inv.getArgument(0));

        assertThat(handler().create(create(false, "12.300"))).isNotNull(); // scale 3, value 2 dp — fine
    }

    @Test
    void aBackwardsValidityWindowIsRejected() {
        Instant now = Instant.now();
        assertThatExceptionOfType(MarkupException.InvalidValidityWindow.class)
                .isThrownBy(() -> handler().create(create(false, "25", now, now.minusSeconds(1))));
    }

    @Test
    void aServiceIdWithoutAServiceTypeIsAnInvalidScope() {
        CreateMarkup bad = new CreateMarkup(null, UUID.randomUUID(), SUPPLIER, new BigDecimal("10"), null,
                null, null, ADMIN, false);
        assertThatExceptionOfType(MarkupException.InvalidScope.class).isThrownBy(() -> handler().create(bad));
    }

    @Test
    void deactivateFlipsTheRowAndPublishes() {
        Markup row = existingRow("10");
        when(repository.findById(row.id())).thenReturn(Optional.of(row));
        when(repository.save(any())).thenAnswer(inv -> inv.getArgument(0));

        handler().deactivate(new DeactivateMarkup(row.id(), ADMIN));

        assertThat(row.isActive()).isFalse();
        verify(events).publishEvent(any(MarkupEvent.Changed.class));
    }

    @Test
    void deactivatingAnUnknownRowFails() {
        UUID id = UUID.randomUUID();
        when(repository.findById(id)).thenReturn(Optional.empty());

        assertThatExceptionOfType(MarkupException.NotFound.class)
                .isThrownBy(() -> handler().deactivate(new DeactivateMarkup(id, ADMIN)));
    }

    @Test
    void deactivatingWithoutAMarkupIdIsAValidationErrorNotANotFound() {
        // F4: a null id is a caller bug (400), not "not found: null" (404).
        assertThatExceptionOfType(MarkupException.MissingMarkupId.class)
                .isThrownBy(() -> handler().deactivate(new DeactivateMarkup(null, ADMIN)));
    }

    @Test
    void deactivatingAnAlreadyInactiveRowFails() {
        Markup row = existingRow("10");
        row.deactivate(ADMIN);
        when(repository.findById(row.id())).thenReturn(Optional.of(row));

        assertThatExceptionOfType(MarkupException.AlreadyDeactivated.class)
                .isThrownBy(() -> handler().deactivate(new DeactivateMarkup(row.id(), ADMIN)));
    }
}
