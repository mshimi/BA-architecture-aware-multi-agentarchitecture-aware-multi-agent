package com.example.demo.getyourguide.internal.application.usecases;

import com.example.demo.getyourguide.internal.application.usecases.UseCaseContract.*;
import com.example.demo.getyourguide.internal.domain.product.pricing.RetailPricingPolicy.AdjustmentMethod;
import com.example.demo.getyourguide.internal.domain.product.ticketing.TicketCategory;
import com.example.demo.shared.domain.money.Currency;
import com.example.demo.shared.domain.Result;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.List;
import java.util.UUID;

/**
 * Pricing section of UC-04: explicitly replace a draft option's managed complete prices or
 * source-derived policy, retaining schedule, sibling options and all other settings.
 * Managed prices include pickup; no additional source transfer or markup is added.
 * FromSource requires an explicit percentage method and rounding and currently uses source currency;
 * no implicit FX or fallback to managed prices occurs. This configures future pricing, not sales readiness.
 * Requires the owner version and retry identity. An actual change increments revision/audit atomically.
 */
public interface ConfigureOptionPricingUseCase {
    Result<ProductView, Failure> execute(Command command);
    record Command(AdminContext context, UUID productId, UUID optionId, long expectedVersion, Input pricing) {}
    enum Mode { MANAGED, FROM_SOURCE }
    record Input(Mode mode, Currency currency, List<Price> prices, BigDecimal percentage,
                 AdjustmentMethod adjustmentMethod, RoundingMode roundingMode) {}
    /** Untiered complete retail amount per category ticket, or per GROUP ticket. Zero is allowed. */
    record Price(TicketCategory category, BigDecimal amount) {}
}
