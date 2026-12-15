package com.example.demo.catalog.internal.domain.commercials;

import com.example.demo.catalog.internal.domain.commercials.config.ConflictStrategy;
import com.example.demo.catalog.internal.domain.commercials.pricing.Party;
import com.example.demo.catalog.internal.domain.commercials.pricing.PriceRule;
import com.example.demo.catalog.internal.domain.excursion.ExcursionType;
import com.example.demo.shared.domain.money.Money;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

/**
 * Gathers all of an excursion's price rules — active and retired — for the commercials aggregate (the rules
 * themselves are the price history, so a retired rule is kept, not deleted). Editing a price means adding a new
 * rule and deactivating the old one. Owns the cheapest-first resolution used at quote time; callers go through
 * {@link ExcursionCommercials} rather than reading rules directly.
 */
final class Pricing {

    private final List<PriceRule> rules;

    Pricing(List<PriceRule> rules) {
        this.rules = new ArrayList<>(rules);
    }

    void add(PriceRule rule) {
        rules.add(rule);
    }

    Optional<PriceRule> find(UUID ruleId) {
        return rules.stream().filter(r -> r.id().equals(ruleId)).findFirst();
    }

    List<PriceRule> all() {
        return List.copyOf(rules);
    }

    /**
     * Deactivate every active rule — the type-change cascade (D2): after SHARED ↔ PRIVATE the surviving rules
     * are of the wrong pricing shape and must never win a quote again; the excursion is re-priced from scratch.
     * Idempotent; returns how many rules actually flipped.
     */
    int deactivateAll() {
        int deactivated = 0;
        for (PriceRule rule : rules) {
            if (rule.deactivate()) {
                deactivated++;
            }
        }
        return deactivated;
    }

    /**
     * The winning price rule for a departure on {@code departureDate}, booked on {@code bookingDate} at
     * {@code startTime}, for the given {@code party} — the active rule whose kind matches the excursion's
     * {@code type}, whose windows and start-times match, that can price the party, and that wins under the
     * {@code conflict} strategy. Empty when none apply. Quoting reads the chosen rule for its id + per-unit price
     * (and brackets); its {@link PriceRule#baseCost} gives the total.
     *
     * <p>The type check is defence in depth for D2: the type-change cascade deactivates mismatched rules, but a
     * rule of the wrong shape (a per-person rule on a group-priced excursion, or vice versa) must never win a
     * quote even if one survives — it would price the reference party with the wrong arithmetic.
     *
     * <p>All four {@link ConflictStrategy} values are implemented; each is a total order over the applicable
     * rules (see {@link #wins}), so resolution is deterministic whatever the strategy.
     */
    Optional<PriceRule> resolveRule(LocalDate departureDate, LocalDate bookingDate, String startTime, Party party,
            ExcursionType type, ConflictStrategy conflict) {
        PriceRule best = null;
        Money bestCost = null;
        for (PriceRule rule : rules) {
            if (!rule.matchesType(type) || !rule.isActive()
                    || !rule.appliesOn(departureDate, bookingDate, startTime)) {
                continue;
            }
            Optional<Money> cost = rule.baseCost(party);
            if (cost.isEmpty()) {
                continue;
            }
            if (best == null || wins(conflict, cost.get(), rule, bestCost, best)) {
                best = rule;
                bestCost = cost.get();
            }
        }
        return Optional.ofNullable(best);
    }

    /** Whether {@code (cost, rule)} beats the current best under the {@code conflict} strategy. */
    private static boolean wins(ConflictStrategy conflict, Money cost, PriceRule rule, Money bestCost, PriceRule best) {
        return switch (conflict) {
            case CHEAPEST_FIRST -> cheaper(cost, rule, bestCost, best);
            case NEWEST -> newer(cost, rule, bestCost, best);
            case PRIORITY -> higherPriority(cost, rule, bestCost, best);
            case MOST_SPECIFIC -> moreSpecific(cost, rule, bestCost, best);
        };
    }

    /** Cheapest-first ordering: lower cost wins; ties break by higher priority, then the more recently created rule. */
    private static boolean cheaper(Money cost, PriceRule rule, Money bestCost, PriceRule best) {
        int cmp = cost.compareTo(bestCost);
        if (cmp != 0) {
            return cmp < 0;
        }
        if (rule.priority().value() != best.priority().value()) {
            return rule.priority().value() > best.priority().value();
        }
        return rule.createdAt().isAfter(best.createdAt());
    }

    /** Newest-first ordering: the more recently created rule wins; ties (same instant) break by lower cost. */
    private static boolean newer(Money cost, PriceRule rule, Money bestCost, PriceRule best) {
        if (!rule.createdAt().equals(best.createdAt())) {
            return rule.createdAt().isAfter(best.createdAt());
        }
        return cost.compareTo(bestCost) < 0;
    }

    /** Priority ordering: higher {@code priority} wins; ties break by lower cost, then the newer rule. */
    private static boolean higherPriority(Money cost, PriceRule rule, Money bestCost, PriceRule best) {
        if (rule.priority().value() != best.priority().value()) {
            return rule.priority().value() > best.priority().value();
        }
        int cmp = cost.compareTo(bestCost);
        if (cmp != 0) {
            return cmp < 0;
        }
        return rule.createdAt().isAfter(best.createdAt());
    }

    /**
     * Most-specific ordering: the rule with the most narrowing constraints wins. Specificity is a score —
     * an explicit start-time set (+4) outweighs a bounded booking window (+2) outweighs a closed departure
     * window (+1) — so a rule scoped to a slot always beats one scoped only by dates, whatever the price.
     * Ties break by higher priority, then lower cost, then the newer rule.
     */
    private static boolean moreSpecific(Money cost, PriceRule rule, Money bestCost, PriceRule best) {
        int score = specificity(rule);
        int bestScore = specificity(best);
        if (score != bestScore) {
            return score > bestScore;
        }
        return higherPriority(cost, rule, bestCost, best);
    }

    private static int specificity(PriceRule rule) {
        int score = 0;
        if (!rule.startTimeSet().isEmpty()) {
            score += 4;
        }
        if (!rule.bookingWindow().isUnbounded()) {
            score += 2;
        }
        if (!rule.departureWindow().isOpenEnded()) {
            score += 1;
        }
        return score;
    }
}
