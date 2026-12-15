package com.example.demo.fulfilment.internal.domain.money;

import com.example.demo.shared.domain.money.Money;
import java.math.BigDecimal;

/**
 * A supplier cost marked up to a selling price — what we pay, the percentage added, what that added, and what
 * the customer pays. All four are stored, not derived: the markup applied at sale is a fact of the sale, and
 * recomputing it later from a percentage that has since moved would rewrite what was charged.
 *
 * <p>A record because it lives inside JSONB documents, and JSON serialization reads public accessors.
 */
public record MarkedUpPrice(Money cost, BigDecimal markupPercentage, Money markupAmount, Money sales) {

    public static MarkedUpPrice of(Money cost, BigDecimal markupPercentage, Money markupAmount, Money sales) {
        return new MarkedUpPrice(cost, markupPercentage, markupAmount, sales);
    }
}
