package com.example.demo.promocode.internal.infrastructure;

import com.example.demo.promocode.PromoCodeProvider;
import com.example.demo.promocode.internal.domain.Codes;
import com.example.demo.promocode.internal.domain.PromoCode;
import com.example.demo.promocode.internal.domain.PromoCodeRedemptionRepository;
import com.example.demo.promocode.internal.domain.PromoCodeRepository;
import com.example.demo.shared.domain.Result;
import java.util.Optional;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

/**
 * Default {@link PromoCodeProvider}: normalize the typed code, load the single row by its unique index,
 * and fold the entity's rule chain into the port {@link Result}. Deliberately <em>uncached</em> (unlike
 * {@code MarkupResolver}): resolution is one indexed lookup per checkout — not per page render — and
 * freshness matters, since a stale {@code redeemed_count} or {@code active} flag could hand out a code
 * that is already spent or withdrawn.
 */
@Component
class PromoCodeDiscountResolver implements PromoCodeProvider {

    private final PromoCodeRepository promoCodes;
    private final PromoCodeRedemptionRepository redemptions;
    private final java.time.Clock clock;

    PromoCodeDiscountResolver(PromoCodeRepository promoCodes, PromoCodeRedemptionRepository redemptions,
            java.time.Clock clock) {
        this.clock = clock;
        this.promoCodes = promoCodes;
        this.redemptions = redemptions;
    }

    @Override
    @Transactional(readOnly = true)
    public Result<Discount, Failure> discountFor(Request request) {
        String normalized = Codes.normalize(request.code());
        if (normalized == null || normalized.isBlank()) {
            return Result.failure(Failure.CODE_NOT_FOUND);
        }
        Optional<PromoCode> found = promoCodes.findByCode(normalized);
        if (found.isEmpty()) {
            return Result.failure(Failure.CODE_NOT_FOUND);
        }
        PromoCode code = found.get();
        // Only asked for a customer-scoped code, and only when we have somebody to ask about: the "one use
        // each" rule is the only reason to touch the redemption table on a read path.
        boolean alreadyUsed = code.isCustomerScoped() && request.customerId() != null
                && redemptions.existsStandingForCustomer(code.id(), request.customerId());

        return code.checkEligibility(request.departureDate(), request.bookingDate(),
                        request.supplierId(), request.serviceType(), request.customerId(), alreadyUsed,
                        request.lineTotal(), request.currency(), clock.instant())
                .<Result<Discount, Failure>>map(Result::failure)
                .orElseGet(() -> Result.success(new Discount(code.id(), code.percentage(),
                        code.maxDiscountAmount(), code.moneyCurrency())));
    }
}
