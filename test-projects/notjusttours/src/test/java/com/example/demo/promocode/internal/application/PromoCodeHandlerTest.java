package com.example.demo.promocode.internal.application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.example.demo.promocode.internal.domain.Partner;
import com.example.demo.promocode.internal.domain.PromoCode;
import com.example.demo.promocode.internal.domain.PromoCodeException;
import com.example.demo.promocode.internal.domain.PromoCodeRepository;
import com.example.demo.promocode.internal.domain.PartnerRepository;
import com.example.demo.supplier.SupplierQueries;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

/**
 * The cross-aggregate rules of {@link PromoCodeHandler}: custom-code duplicates, generated-code retry on
 * collision, batch bounds, partner / supplier reference validation and the deactivate paths.
 */
class PromoCodeHandlerTest {

    private static final UUID ADMIN = UUID.randomUUID();

    private PromoCodeRepository promoCodes;
    private PartnerRepository partners;
    private SupplierQueries suppliers;
    private PromoCodeHandler handler;

    @BeforeEach
    void setUp() {
        promoCodes = mock(PromoCodeRepository.class);
        partners = mock(PartnerRepository.class);
        suppliers = mock(SupplierQueries.class);
        handler = new PromoCodeHandler(promoCodes, partners, suppliers);
        when(promoCodes.save(any())).thenAnswer(invocation -> invocation.getArgument(0));
        when(promoCodes.saveAll(any())).thenAnswer(invocation -> invocation.getArgument(0));
    }

    private static PromoCodeHandler.CreateCode createCommand(String code, UUID partnerId, UUID supplierId) {
        return new PromoCodeHandler.CreateCode(code, 15, null, null, null, null, null, supplierId,
                null, partnerId, null, ADMIN);
    }

    @Test
    void createNormalizesAndStoresACustomCode() {
        when(promoCodes.existsByCode("SUMMER25")).thenReturn(false);

        PromoCodeHandler.CreatedCode created = handler.create(createCommand("  summer25 ", null, null));

        assertThat(created.code()).isEqualTo("SUMMER25");
        verify(promoCodes).save(any(PromoCode.class));
    }

    @Test
    void createRejectsADuplicateCustomCode() {
        when(promoCodes.existsByCode("SUMMER25")).thenReturn(true);

        assertThatThrownBy(() -> handler.create(createCommand("summer25", null, null)))
                .isInstanceOf(PromoCodeException.DuplicateCode.class);
        verify(promoCodes, never()).save(any());
    }

    @Test
    void createGeneratesACodeAndRetriesOnACollision() {
        // First generated candidate collides, the second is free — the handler must keep going.
        when(promoCodes.existsByCode(anyString())).thenReturn(true, false);

        PromoCodeHandler.CreatedCode created = handler.create(createCommand(null, null, null));

        assertThat(created.code()).matches("[ABCDEFGHJKLMNPQRSTUVWXYZ23456789]{8}");
    }

    @Test
    void createValidatesTheAttributionPartner() {
        UUID unknown = UUID.randomUUID();
        when(partners.findById(unknown)).thenReturn(Optional.empty());
        assertThatThrownBy(() -> handler.create(createCommand("SUMMER25", unknown, null)))
                .isInstanceOf(PromoCodeException.PartnerNotFound.class);

        Partner inactive = Partner.promoter("Sam", null, null, ADMIN);
        inactive.deactivate(ADMIN);
        when(partners.findById(inactive.id())).thenReturn(Optional.of(inactive));
        assertThatThrownBy(() -> handler.create(createCommand("SUMMER25", inactive.id(), null)))
                .isInstanceOf(PromoCodeException.PartnerDeactivated.class);
    }

    @Test
    void createValidatesTheSupplierReference() {
        UUID supplierId = UUID.randomUUID();
        when(suppliers.isActiveSupplier(supplierId)).thenReturn(Optional.empty()); // unknown to the supplier module

        assertThatThrownBy(() -> handler.create(createCommand("SUMMER25", null, supplierId)))
                .isInstanceOf(PromoCodeException.SupplierNotFound.class);
    }

    @Test
    void generateBatchRequiresAPartnerAndABoundedCount() {
        assertThatThrownBy(() -> handler.generateBatch(batchCommand(null, 10)))
                .isInstanceOf(PromoCodeException.MissingPartner.class);

        UUID partnerId = activePartner();
        assertThatThrownBy(() -> handler.generateBatch(batchCommand(partnerId, 0)))
                .isInstanceOf(PromoCodeException.InvalidBatchSize.class);
        assertThatThrownBy(() -> handler.generateBatch(batchCommand(partnerId, 501)))
                .isInstanceOf(PromoCodeException.InvalidBatchSize.class);
    }

    @Test
    void generateBatchCreatesCountCodesSharingOneBatchId() {
        UUID partnerId = activePartner();
        when(promoCodes.existsByCode(anyString())).thenReturn(false);

        UUID batchId = handler.generateBatch(batchCommand(partnerId, 5));

        @SuppressWarnings("unchecked")
        ArgumentCaptor<List<PromoCode>> saved = ArgumentCaptor.forClass(List.class);
        verify(promoCodes).saveAll(saved.capture());
        assertThat(saved.getValue()).hasSize(5)
                .allSatisfy(code -> {
                    assertThat(code.batchId()).isEqualTo(batchId);
                    assertThat(code.partnerId()).isEqualTo(partnerId);
                    assertThat(code.percentage()).isEqualTo(15);
                });
    }

    @Test
    void deactivateMapsMissingAndRepeatedCallsToTypedErrors() {
        UUID unknown = UUID.randomUUID();
        when(promoCodes.findById(unknown)).thenReturn(Optional.empty());
        assertThatThrownBy(() -> handler.deactivate(unknown, ADMIN))
                .isInstanceOf(PromoCodeException.CodeNotFound.class);

        PromoCode spent = PromoCode.create("X123", 10, null, null, null, null, null, null, null, null, null, null, ADMIN);
        spent.deactivate(ADMIN);
        when(promoCodes.findById(spent.id())).thenReturn(Optional.of(spent));
        assertThatThrownBy(() -> handler.deactivate(spent.id(), ADMIN))
                .isInstanceOf(PromoCodeException.AlreadyDeactivated.class);
    }

    private UUID activePartner() {
        Partner partner = Partner.promoter("Sam", null, null, ADMIN);
        when(partners.findById(partner.id())).thenReturn(Optional.of(partner));
        return partner.id();
    }

    private static PromoCodeHandler.GenerateBatch batchCommand(UUID partnerId, int count) {
        return new PromoCodeHandler.GenerateBatch(partnerId, count, 15, null, null, null, null, null, null,
                null, null, ADMIN);
    }
}
