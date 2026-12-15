package com.example.demo.catalog.internal.domain.commercials;

import com.example.demo.catalog.internal.domain.commercials.config.OfferStrategy;
import com.example.demo.catalog.internal.domain.commercials.offer.Offer;
import com.example.demo.shared.domain.money.Money;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

/**
 * Gathers all of an excursion's offers — live and withdrawn — for the commercials aggregate. Like price rules, a
 * withdrawn offer is kept (disabled), not deleted. Owns the best-offer resolution used at quote time.
 */
final class Offers {

    private final List<Offer> offers;

    Offers(List<Offer> offers) {
        this.offers = new ArrayList<>(offers);
    }

    void add(Offer offer) {
        offers.add(offer);
    }

    Optional<Offer> find(UUID offerId) {
        return offers.stream().filter(o -> o.id().equals(offerId)).findFirst();
    }

    List<Offer> all() {
        return List.copyOf(offers);
    }

    /**
     * Withdraw every live offer — the currency-change cascade: amount-based offers are denominated in the old
     * currency, and even percentage offers advertised against prices that no longer exist. Withdrawn offers are
     * kept as history, exactly like a single withdraw. Idempotent; returns how many actually flipped.
     */
    int withdrawAll() {
        int withdrawn = 0;
        for (Offer offer : offers) {
            if (offer.withdraw()) {
                withdrawn++;
            }
        }
        return withdrawn;
    }

    /**
     * The applicable offer outcome for a departure on {@code departureDate}, booked on {@code bookingDate} at
     * {@code startTime}, applied to the gross {@code base}. Under {@link OfferStrategy#APPLY_BEST} — the live,
     * matching offer that yields the lowest final price. Under {@link OfferStrategy#STACK} — every live, matching,
     * price-lowering offer folded in sequence (see {@link #stacked}); the reported id/kind are the single largest
     * contributor's (the quote surface carries one offer), the saving is the combined total. Empty when the strategy
     * is {@link OfferStrategy#NONE} or no offer lowers the price.
     */
    Optional<AppliedOffer> bestOffer(Money base, LocalDate departureDate, LocalDate bookingDate, String startTime,
            OfferStrategy strategy) {
        if (strategy == OfferStrategy.NONE) {
            return Optional.empty();
        }
        List<Offer> applicable = new ArrayList<>();
        for (Offer offer : offers) {
            if (!offer.isDisabled() && offer.appliesFor(departureDate, bookingDate, startTime)) {
                applicable.add(offer);
            }
        }
        if (strategy == OfferStrategy.STACK) {
            return stacked(base, applicable);
        }
        Offer best = null;
        Money bestFinal = null;
        for (Offer offer : applicable) {
            Money price = offer.apply(base);
            if (price.compareTo(base) >= 0) {
                continue; // only keep offers that actually lower the price
            }
            if (best == null || price.compareTo(bestFinal) < 0) {
                best = offer;
                bestFinal = price;
            }
        }
        if (best == null) {
            return Optional.empty();
        }
        return Optional.of(new AppliedOffer(best.id(), best.kind().name(), base.subtract(bestFinal)));
    }

    /**
     * STACK: fold every applicable offer over the base in a deterministic band order — fixed prices first (they
     * rebase; the "must lower" guard makes the lowest fixed price win regardless of iteration order), then the
     * percentage kinds, then amounts off — each step only applied when it lowers the running price, which also
     * clamps the fold at the cheapest reachable price rather than below zero (each {@code Offer.apply} clamps its
     * own arithmetic). Within a band, older offers fold first (createdAt, then id) so the outcome is stable
     * across reloads.
     */
    private Optional<AppliedOffer> stacked(Money base, List<Offer> applicable) {
        applicable.sort(java.util.Comparator
                .comparingInt((Offer o) -> switch (o.kind()) {
                    case FIXED_PRICE -> 0;
                    case PERCENTAGE_DISCOUNT, EARLY_BOOKING -> 1;
                    case MINUS_PRICE -> 2;
                })
                .thenComparing(Offer::createdAt)
                .thenComparing(Offer::id));
        Money current = base;
        Offer top = null;
        Money topSaving = null;
        for (Offer offer : applicable) {
            Money next = offer.apply(current);
            if (next.compareTo(current) >= 0) {
                continue; // this offer does not lower the running price — skip, same rule as apply-best
            }
            Money saved = current.subtract(next);
            if (topSaving == null || saved.compareTo(topSaving) > 0) {
                top = offer;
                topSaving = saved;
            }
            current = next;
        }
        if (top == null) {
            return Optional.empty();
        }
        return Optional.of(new AppliedOffer(top.id(), top.kind().name(), base.subtract(current)));
    }
}
