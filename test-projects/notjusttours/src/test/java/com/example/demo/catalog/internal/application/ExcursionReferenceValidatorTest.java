package com.example.demo.catalog.internal.application;

import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.example.demo.catalog.internal.domain.excursion.ExcursionBuilder.AreaTransferInput;
import com.example.demo.catalog.internal.domain.excursion.ExcursionException;
import com.example.demo.catalog.internal.domain.excursion.classification.ExcursionRefAssignments.BookingFieldAssignment;
import com.example.demo.catalog.internal.domain.excursion.transfer.PickupTimeWindow;
import com.example.demo.catalog.internal.external.ExcursionRefGateway;
import com.example.demo.catalog.internal.external.GeographyGateway;
import com.example.demo.catalog.internal.external.SupplierGateway;
import java.math.BigDecimal;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.Test;

/**
 * Unit test for {@link ExcursionReferenceValidator}: the three anti-corruption gateways are mocked, and each method
 * is checked for the unknown ({@code does not exist}), inactive ({@code is not active}) and all-active paths, plus
 * that {@code null} inputs are skipped. The gateways expose the {@code active()} re-check as an
 * {@code Optional<Boolean>} ({@code empty} = unknown, present-but-false = inactive).
 */
class ExcursionReferenceValidatorTest {

    private final SupplierGateway suppliers = mock(SupplierGateway.class);
    private final GeographyGateway geography = mock(GeographyGateway.class);
    private final ExcursionRefGateway excursionRefs = mock(ExcursionRefGateway.class);
    private final ExcursionReferenceValidator validator =
            new ExcursionReferenceValidator(suppliers, geography, excursionRefs);

    // ── Supplier ──────────────────────────────────────────────────────────────────────────────────────

    @Test
    void supplierMustBeAnActiveExcursionProvider() {
        UUID supplierId = UUID.randomUUID();
        when(suppliers.isActiveExcursionSupplier(supplierId)).thenReturn(true);
        assertThatCode(() -> validator.validateSupplier(supplierId)).doesNotThrowAnyException();

        UUID inactive = UUID.randomUUID();
        when(suppliers.isActiveExcursionSupplier(inactive)).thenReturn(false);
        assertThatThrownBy(() -> validator.validateSupplier(inactive))
                .isInstanceOf(ExcursionException.InvalidSupplier.class);

        assertThatThrownBy(() -> validator.validateSupplier(null))
                .isInstanceOf(ExcursionException.InvalidSupplier.class);
    }

    // ── City ──────────────────────────────────────────────────────────────────────────────────────────

    @Test
    void cityMustExistAndBeActiveWhenSet() {
        UUID cityId = UUID.randomUUID();

        // unknown → does not exist
        when(geography.cityActive(cityId)).thenReturn(Optional.empty());
        assertThatThrownBy(() -> validator.validateCity(cityId))
                .isInstanceOf(ExcursionException.InvalidReference.class)
                .hasMessageContaining("does not exist");

        // exists but inactive → is not active
        when(geography.cityActive(cityId)).thenReturn(Optional.of(false));
        assertThatThrownBy(() -> validator.validateCity(cityId))
                .isInstanceOf(ExcursionException.InvalidReference.class)
                .hasMessageContaining("is not active");

        // active → ok
        when(geography.cityActive(cityId)).thenReturn(Optional.of(true));
        assertThatCode(() -> validator.validateCity(cityId)).doesNotThrowAnyException();

        // null → skipped
        assertThatCode(() -> validator.validateCity(null)).doesNotThrowAnyException();
    }

    // ── Transfer areas ──────────────────────────────────────────────────────────────────────────────

    @Test
    void everyTransferAreaMustExistAndBeActive() {
        UUID areaId = UUID.randomUUID();
        AreaTransferInput transfer = new AreaTransferInput(areaId, new BigDecimal("10.00"), PickupTimeWindow.of(30, 45));

        when(geography.areaActive(areaId)).thenReturn(Optional.empty());
        assertThatThrownBy(() -> validator.validateAreaTransfers(List.of(transfer)))
                .isInstanceOf(ExcursionException.InvalidReference.class)
                .hasMessageContaining("transfer area");

        when(geography.areaActive(areaId)).thenReturn(Optional.of(true));
        assertThatCode(() -> validator.validateAreaTransfers(List.of(transfer))).doesNotThrowAnyException();

        assertThatCode(() -> validator.validateAreaTransfers(null)).doesNotThrowAnyException();
    }

    // ── Classification (excursionref) ────────────────────────────────────────────────────────────────

    @Test
    void classificationIdsMustExistAndBeActive() {
        UUID categoryId = UUID.randomUUID();

        when(excursionRefs.categoryActive(categoryId)).thenReturn(Optional.empty());
        assertThatThrownBy(() -> validator.validateClassification(Set.of(categoryId), null, null, null, null))
                .isInstanceOf(ExcursionException.InvalidReference.class)
                .hasMessageContaining("category");

        UUID tagId = UUID.randomUUID();
        when(excursionRefs.tagActive(tagId)).thenReturn(Optional.of(false));
        assertThatThrownBy(() -> validator.validateClassification(null, Set.of(tagId), null, null, null))
                .isInstanceOf(ExcursionException.InvalidReference.class)
                .hasMessageContaining("is not active");

        // all null → nothing to validate
        assertThatCode(() -> validator.validateClassification(null, null, null, null, null)).doesNotThrowAnyException();
    }

    @Test
    void bookingFieldAssignmentsAreValidatedByTheirFieldId() {
        UUID fieldId = UUID.randomUUID();
        BookingFieldAssignment assignment =
                new BookingFieldAssignment(fieldId, true, BookingFieldAssignment.Scope.PER_BOOKING, 1);
        when(excursionRefs.bookingFieldActive(fieldId)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> validator.validateClassification(null, null, null, null, List.of(assignment)))
                .isInstanceOf(ExcursionException.InvalidReference.class)
                .hasMessageContaining("booking field");
    }
}
