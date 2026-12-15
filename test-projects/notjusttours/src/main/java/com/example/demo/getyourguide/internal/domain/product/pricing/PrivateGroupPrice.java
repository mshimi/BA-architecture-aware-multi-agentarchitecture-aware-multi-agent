package com.example.demo.getyourguide.internal.domain.product.pricing;
import com.example.demo.shared.domain.money.Money;
import com.example.demo.getyourguide.internal.domain.product.ticketing.TicketCategory;
import java.math.BigDecimal;
import java.util.List;
/** One advertised group price covers the most expensive admissible complete source party. */
public final class PrivateGroupPrice {
    private PrivateGroupPrice() {}
    public static Money calculate(RetailPricingPolicy policy,List<Money> costs,BigDecimal commission) {
        if(costs.isEmpty()) throw new IllegalArgumentException("Complete costs for all group sizes are required");
        Money maximum=costs.getFirst();
        for(var cost:costs) {
            if(cost.currency()!=maximum.currency() || cost.isNegative()) throw new IllegalArgumentException("Invalid private cost currency");
            if(cost.amount().compareTo(maximum.amount())>0) maximum=cost;
        }
        if(policy instanceof RetailPricingPolicy.FromSource derived) return derived.applyTo(maximum,commission);
        PricingValidation.validate(policy);
        var managed=(RetailPricingPolicy.Managed)policy;
        if(managed.prices().size()!=1 || managed.prices().getFirst().category()!=TicketCategory.GROUP)
            throw new IllegalArgumentException("A private package needs one complete GROUP selling price");
        var price=managed.prices().getFirst().unitPrice();
        com.example.demo.getyourguide.internal.domain.configuration.GygConfiguration.validateCommission(commission);
        if(price.currency()!=maximum.currency() || price.amount().multiply(BigDecimal.ONE.subtract(commission.movePointLeft(2))).compareTo(maximum.amount())<0)
            throw new IllegalArgumentException("Group selling price does not cover the highest package cost after commission");
        return price;
    }
}
