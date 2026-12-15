package com.example.demo.getyourguide.internal.domain.product.pricing;

import com.example.demo.shared.domain.money.Currency;
import com.example.demo.shared.domain.money.Money;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.List;
import java.util.Objects;

/** Exactly one pricing policy per option. Managed amounts are complete retail, including pickup. */
public sealed interface RetailPricingPolicy permits RetailPricingPolicy.Managed, RetailPricingPolicy.FromSource {
    record Managed(Currency currency, List<CategoryRetailPrice> prices) implements RetailPricingPolicy {
        public Managed { prices = List.copyOf(prices); }
    }

    /** Explicit arithmetic: adding a markup differs from recovering a commission deducted from retail. */
    enum AdjustmentMethod { ADD_MARKUP, COVER_COMMISSION, PROFIT_AFTER_COMMISSION }

    /** Applies to a complete NET amount including the selected transfer exactly once, in the same currency. */
    record FromSource(Currency currency, BigDecimal markupPercentage, RoundingMode roundingMode,
                      AdjustmentMethod adjustmentMethod) implements RetailPricingPolicy {
        /** Existing snapshots/three-argument callers used cost-plus markup. */
        public FromSource(Currency currency, BigDecimal markupPercentage, RoundingMode roundingMode) {
            this(currency, markupPercentage, roundingMode, AdjustmentMethod.ADD_MARKUP);
        }
        public FromSource {
            if (adjustmentMethod == null) adjustmentMethod = AdjustmentMethod.ADD_MARKUP;
            if (markupPercentage != null) markupPercentage = markupPercentage.stripTrailingZeros();
        }
        /** New quotes resolve the current module commission; legacy formulas cannot bypass the cost floor. */
        public Money applyTo(Money completeNet, BigDecimal commissionPercentage) {
            com.example.demo.getyourguide.internal.domain.configuration.GygConfiguration.validateCommission(commissionPercentage);
            PricingValidation.validate(this);
            if(completeNet == null || completeNet.currency()!=currency || completeNet.isNegative())
                throw new IllegalArgumentException("Complete source cost must be nonnegative and in the selling currency");
            var retained=BigDecimal.ONE.subtract(commissionPercentage.movePointLeft(2));
            Money price;
            if(adjustmentMethod == AdjustmentMethod.PROFIT_AFTER_COMMISSION) {
                var target=completeNet.amount().multiply(BigDecimal.ONE.add(markupPercentage.movePointLeft(2)));
                price=new Money(target.divide(retained,currency.fractionDigits(),RoundingMode.CEILING),currency);
            } else price=applyTo(completeNet);
            if(price.amount().multiply(retained).compareTo(completeNet.amount()) < 0)
                throw new IllegalArgumentException("Selling price does not cover source cost after GYG commission. Update the pricing policy.");
            return price;
        }
        /** Legacy arithmetic retained for snapshot compatibility; live callers must use the commission-aware overload. */
        public Money applyTo(Money completeNet) {
            if(adjustmentMethod == AdjustmentMethod.PROFIT_AFTER_COMMISSION)
                throw new IllegalArgumentException("GYG commission configuration is required");
            PricingValidation.validate(this);
            Objects.requireNonNull(completeNet, "Complete source NET is required");
            if (completeNet.currency() != currency || completeNet.isNegative())
                throw new IllegalArgumentException("Source NET must be nonnegative and in the pricing currency");
            var rate = markupPercentage.movePointLeft(2);
            var amount = adjustmentMethod == AdjustmentMethod.ADD_MARKUP
                    ? completeNet.amount().multiply(BigDecimal.ONE.add(rate)).setScale(currency.fractionDigits(), roundingMode)
                    : completeNet.amount().divide(BigDecimal.ONE.subtract(rate), currency.fractionDigits(), roundingMode);
            return new Money(amount, currency);
        }
    }
}
