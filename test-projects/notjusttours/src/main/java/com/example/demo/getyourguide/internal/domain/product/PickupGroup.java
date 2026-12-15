package com.example.demo.getyourguide.internal.domain.product;

import com.example.demo.shared.domain.money.Currency;
import java.math.BigDecimal;
import java.util.Comparator;
import java.util.List;
import java.util.UUID;

/**
 * Explicit draft grouping of source transfer rules. Amounts are catalog transfer costs, not GYG retail totals.
 * Every member belongs to the mapping's one excursion; the application resolves these facts from the source.
 * Areas share a city and currency; each area retains its own pickup window.
 */
public record PickupGroup(PricingPolicy pricingPolicy, List<Area> areas, Currency currency, BigDecimal transferAmount) {
    public enum PricingPolicy { MATCHING_PRICE, HIGHEST_PRICE }

    public PickupGroup {
        if (pricingPolicy == null) throw new IllegalArgumentException("Choose a pickup group pricing policy");
        if (areas == null || areas.size() < 2 || areas.size() > 100)
            throw new IllegalArgumentException("A pickup group requires 2–100 areas");
        areas = areas.stream().sorted(Comparator.comparing(Area::areaId)).toList();
        if (areas.stream().map(Area::areaId).distinct().count() != areas.size())
            throw new IllegalArgumentException("A pickup area may only occur once in a group");
        var first = areas.getFirst();
        for (var area : areas) {
            if (!first.cityId().equals(area.cityId()))
                throw new IllegalArgumentException("Grouped pickup areas must belong to the same city");
            if (first.currency() != area.currency())
                throw new IllegalArgumentException("Grouped transfer prices must use the same currency");
            if (pricingPolicy == PricingPolicy.MATCHING_PRICE && first.transferAmount().compareTo(area.transferAmount()) != 0)
                throw new IllegalArgumentException("Transfer prices differ; explicitly choose highest price or keep separate options");
        }
        var maximum = areas.stream().map(Area::transferAmount).max(BigDecimal::compareTo).orElseThrow();
        if (currency != null && currency != first.currency()
                || transferAmount != null && transferAmount.compareTo(maximum) != 0)
            throw new IllegalArgumentException("Group price must match its source rules and selected policy");
        currency = first.currency();
        transferAmount = maximum;
    }

    public static PickupGroup from(PricingPolicy policy, List<Area> areas) {
        return new PickupGroup(policy, areas, null, null);
    }

    /** Source facts captured at creation, retained for review and later option configuration. */
    public record Area(UUID areaId, UUID transferRuleId, UUID cityId, Currency currency,
                       BigDecimal transferAmount, int earliestMinutes, int latestMinutes) {
        public Area {
            if (areaId == null || transferRuleId == null || cityId == null || currency == null || transferAmount == null)
                throw new IllegalArgumentException("Grouping requires resolved area, city, transfer rule and price");
            if (transferAmount.signum() < 0 || earliestMinutes < 0 || latestMinutes < earliestMinutes)
                throw new IllegalArgumentException("Invalid source transfer price or pickup time window");
        }
    }
}

