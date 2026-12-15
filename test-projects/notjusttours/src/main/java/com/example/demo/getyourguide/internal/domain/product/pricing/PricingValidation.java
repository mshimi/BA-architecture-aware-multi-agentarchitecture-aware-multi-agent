package com.example.demo.getyourguide.internal.domain.product.pricing;

import com.example.demo.getyourguide.internal.domain.product.ticketing.TicketCategory;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.HashSet;
import java.util.Set;

/** Rules for writing an initial untiered pricing policy. Persistence restoration remains separate. */
public final class PricingValidation {
    private PricingValidation() {}
    public static void validate(RetailPricingPolicy policy) {
        if (policy == null) throw new IllegalArgumentException("Pricing policy is required");
        if (policy instanceof RetailPricingPolicy.Managed managed) {
            if (managed.currency() == null || managed.prices().isEmpty()) throw new IllegalArgumentException("Choose a currency and at least one managed price");
            var categories = new HashSet<TicketCategory>();
            for (var price : managed.prices()) {
                if (price == null || price.category() == null || price.category() == TicketCategory.COLLECTIVE
                        || !categories.add(price.category())) throw new IllegalArgumentException("Select distinct purchasable ticket categories");
                if (price.participantTier() != null) throw new IllegalArgumentException("Participant price tiers are not supported by this pricing editor");
                if (price.unitPrice() == null || price.unitPrice().currency() != managed.currency() || price.unitPrice().isNegative())
                    throw new IllegalArgumentException("Every managed price must be nonnegative and use the selected currency");
            }
            if (categories.contains(TicketCategory.GROUP) && categories.size() != 1)
                throw new IllegalArgumentException("A group price cannot be mixed with individual category prices");
        } else if (policy instanceof RetailPricingPolicy.FromSource source) {
            if (source.currency() == null || source.markupPercentage() == null || source.markupPercentage().signum() < 0
                    || source.markupPercentage().compareTo(new BigDecimal("1000")) > 0 || source.markupPercentage().scale() > 4)
                throw new IllegalArgumentException("Choose a currency and a percentage from 0 to 1000 with at most four decimal places");
            if (source.adjustmentMethod() == RetailPricingPolicy.AdjustmentMethod.COVER_COMMISSION
                    && source.markupPercentage().compareTo(new BigDecimal("100")) >= 0)
                throw new IllegalArgumentException("Commission must be less than 100 percent");
            if(source.adjustmentMethod() == RetailPricingPolicy.AdjustmentMethod.PROFIT_AFTER_COMMISSION && source.roundingMode()!=RoundingMode.CEILING)
                throw new IllegalArgumentException("Profit after commission must round up to protect cost recovery");
            if (source.roundingMode() == null || !Set.of(RoundingMode.HALF_UP, RoundingMode.CEILING, RoundingMode.DOWN).contains(source.roundingMode()))
                throw new IllegalArgumentException("Choose nearest, round-up or round-down currency rounding");
        }
    }
}
