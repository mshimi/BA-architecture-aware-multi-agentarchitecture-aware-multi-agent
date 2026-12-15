package com.example.demo.promocode.internal.application;

import com.example.demo.promocode.internal.domain.Codes;
import com.example.demo.promocode.internal.domain.Partner;
import com.example.demo.promocode.internal.domain.PartnerRepository;
import com.example.demo.promocode.internal.domain.PromoCode;
import com.example.demo.promocode.internal.domain.PromoCodeException;
import com.example.demo.promocode.internal.domain.PromoCodeRepository;
import com.example.demo.shared.annotations.UseCase;
import com.example.demo.supplier.SupplierQueries;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import org.springframework.transaction.annotation.Transactional;

/**
 * Write side of promo codes: single creates (admin-chosen custom code or a generated one), batch
 * generation for a partner's printable list, and one-way deactivation.
 *
 * <p>Validation is layered: format/percentage/window invariants live on {@link PromoCode} and
 * {@link Codes}; this handler adds the cross-aggregate checks — the attribution partner must exist and
 * be active, and a referenced supplier must be known to the supplier module
 * ({@link SupplierQueries#isActiveSupplier} — a cold-path typo guard; the resolver hot path never calls
 * out). Generated code uniqueness is ensured by an {@code existsByCode} probe with a bounded retry, with
 * the DB unique index as the concurrent-writer backstop.
 */
@UseCase
public class PromoCodeHandler {

    /** Hard cap on one generated batch — a printable list, not a bulk import. */
    static final int MAX_BATCH = 500;

    private static final int GENERATE_RETRIES = 5;

    private final PromoCodeRepository promoCodes;
    private final PartnerRepository partners;
    private final SupplierQueries suppliers;

    PromoCodeHandler(PromoCodeRepository promoCodes, PartnerRepository partners, SupplierQueries suppliers) {
        this.promoCodes = promoCodes;
        this.partners = partners;
        this.suppliers = suppliers;
    }

    /** Create one code — with the admin's custom value when given, else a generated one. */
    @Transactional
    public CreatedCode create(CreateCode command) {
        validateReferences(command.partnerId(), command.supplierId());
        String codeValue;
        if (command.code() != null && !command.code().isBlank()) {
            codeValue = Codes.requireCustom(command.code());
            if (promoCodes.existsByCode(codeValue)) {
                throw new PromoCodeException.DuplicateCode(codeValue);
            }
        } else {
            codeValue = freshGeneratedCode();
        }
        PromoCode code = PromoCode.create(codeValue, command.percentage(), command.travelFrom(),
                command.travelTill(), command.bookingFrom(), command.bookingTill(), command.serviceType(),
                command.supplierId(), command.maxRedemptions(), command.partnerId(), null, command.note(),
                command.adminId());
        Targeting targeting = command.targeting() == null ? Targeting.none() : command.targeting();
        code.restrictTo(targeting.customerIds(), targeting.activatesAt(), targeting.minSpendAmount(),
                targeting.maxDiscountAmount(), targeting.moneyCurrency());
        promoCodes.save(code);
        return new CreatedCode(code.id(), code.code());
    }

    /**
     * Generate {@code count} codes for a partner as one printable batch. All codes share the rules and
     * the returned {@code batchId}; the whole batch is one transaction (all or nothing).
     */
    @Transactional
    public UUID generateBatch(GenerateBatch command) {
        if (command.partnerId() == null) {
            throw new PromoCodeException.MissingPartner();
        }
        if (command.count() < 1 || command.count() > MAX_BATCH) {
            throw new PromoCodeException.InvalidBatchSize(command.count(), MAX_BATCH);
        }
        validateReferences(command.partnerId(), command.supplierId());

        UUID batchId = UUID.randomUUID();
        List<PromoCode> batch = new ArrayList<>(command.count());
        for (int i = 0; i < command.count(); i++) {
            batch.add(PromoCode.create(freshGeneratedCode(), command.percentage(), command.travelFrom(),
                    command.travelTill(), command.bookingFrom(), command.bookingTill(), command.serviceType(),
                    command.supplierId(), command.maxRedemptions(), command.partnerId(), batchId,
                    command.note(), command.adminId()));
        }
        promoCodes.saveAll(batch);
        return batchId;
    }

    @Transactional
    public void deactivate(UUID codeId, UUID adminId) {
        PromoCode code = promoCodes.findById(codeId)
                .orElseThrow(() -> new PromoCodeException.CodeNotFound(codeId));
        if (!code.deactivate(adminId)) {
            throw new PromoCodeException.AlreadyDeactivated(codeId);
        }
        promoCodes.save(code);
    }

    /** The attribution partner (when set) must exist and be active; a supplier (when set) must be known. */
    private void validateReferences(UUID partnerId, UUID supplierId) {
        if (partnerId != null) {
            Partner partner = partners.findById(partnerId)
                    .orElseThrow(() -> new PromoCodeException.PartnerNotFound(partnerId));
            if (!partner.isActive()) {
                throw new PromoCodeException.PartnerDeactivated(partnerId);
            }
        }
        if (supplierId != null && suppliers.isActiveSupplier(supplierId).isEmpty()) {
            throw new PromoCodeException.SupplierNotFound(supplierId);
        }
    }

    /** A generated code that is free right now — collisions are ~impossible (32^8 space) but probed anyway. */
    private String freshGeneratedCode() {
        for (int attempt = 0; attempt < GENERATE_RETRIES; attempt++) {
            String candidate = Codes.generate();
            if (!promoCodes.existsByCode(candidate)) {
                return candidate;
            }
        }
        throw new IllegalStateException("promo code generation kept colliding - alphabet exhausted?");
    }

    public record CreateCode(String code, int percentage, LocalDate travelFrom, LocalDate travelTill,
            LocalDate bookingFrom, LocalDate bookingTill, com.example.demo.supplier.ServiceType serviceType,
            UUID supplierId, Integer maxRedemptions, UUID partnerId, String note, UUID adminId,
            Targeting targeting) {

        /** The plain code — no customer reservation, no schedule, no money rules. Most codes are this. */
        public CreateCode(String code, int percentage, LocalDate travelFrom, LocalDate travelTill,
                LocalDate bookingFrom, LocalDate bookingTill, com.example.demo.supplier.ServiceType serviceType,
                UUID supplierId, Integer maxRedemptions, UUID partnerId, String note, UUID adminId) {
            this(code, percentage, travelFrom, travelTill, bookingFrom, bookingTill, serviceType, supplierId,
                    maxRedemptions, partnerId, note, adminId, Targeting.none());
        }
    }

    /**
     * The optional rules a code may carry beyond its windows, grouped rather than flattened into
     * {@link CreateCode} — which already takes twelve arguments, and where five more positional nulls at the
     * call site would be unreadable and easy to transpose.
     *
     * @param customerIds the customers the code is reserved for; empty means anybody may use it
     */
    public record Targeting(java.util.Set<UUID> customerIds, java.time.Instant activatesAt,
            java.math.BigDecimal minSpendAmount, java.math.BigDecimal maxDiscountAmount,
            com.example.demo.shared.domain.money.Currency moneyCurrency) {

        public static Targeting none() {
            return new Targeting(java.util.Set.of(), null, null, null, null);
        }
    }

    public record GenerateBatch(UUID partnerId, int count, int percentage, LocalDate travelFrom,
            LocalDate travelTill, LocalDate bookingFrom, LocalDate bookingTill,
            com.example.demo.supplier.ServiceType serviceType, UUID supplierId, Integer maxRedemptions,
            String note, UUID adminId) {
    }

    public record CreatedCode(UUID id, String code) {
    }
}
