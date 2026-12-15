package com.example.demo.catalog.internal.domain.excursion.transfer;

import com.example.demo.shared.domain.money.Currency;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.UUID;

/**
 * Fluent builder for {@link TransferPolicy}: the {@link TransferRequirement} is <strong>required</strong> up
 * front; optional per-area rules are then chained and priced in the currency supplied at {@link #build(Currency)}.
 * A convenience for assembling a policy up front (e.g. at excursion creation); ongoing edits go through
 * {@link TransferPolicy#apply(TransferEdit, Currency)}.
 */
public class TransferPolicyBuilder {

    private final TransferRequirement requirement;
    private final List<TransferEdit.AssignArea> areas = new ArrayList<>();

    public TransferPolicyBuilder(TransferRequirement requirement) {
        this.requirement = Objects.requireNonNull(requirement, "requirement is required");
    }

    /** Add a per-area transfer rule (rejected at build time when transfer is {@link TransferRequirement#UNAVAILABLE}). */
    public TransferPolicyBuilder area(UUID areaId, BigDecimal amount, PickupTimeWindow pickupWindow) {
        areas.add(new TransferEdit.AssignArea(areaId, amount, pickupWindow));
        return this;
    }

    /** Assemble the {@link TransferPolicy}, pricing the collected area rules in the given currency. */
    public TransferPolicy build(Currency currency) {
        TransferPolicy policy = TransferPolicy.of(requirement);
        for (TransferEdit.AssignArea area : areas) {
            policy.apply(area, currency);
        }
        return policy;
    }
}