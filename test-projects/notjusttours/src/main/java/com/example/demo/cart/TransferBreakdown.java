package com.example.demo.cart;

import com.example.demo.shared.domain.money.Currency;
import com.example.demo.shared.domain.money.Money;
import java.math.BigDecimal;
import java.util.List;

/**
 * The {@link Breakdown} of a transfer cart item — priced per way. A one-way transfer has a single {@link WayPrice},
 * a round trip has two (outbound + return); each is marked up from cost to sales, and {@code total} is their
 * marked-up sum (also the item's {@link #grandTotal()} — a standalone transfer carries no offer).
 */
public record TransferBreakdown(Direction direction, List<WayPrice> ways, MarkedUpPrice total) implements Breakdown {

    public TransferBreakdown {
        ways = ways == null ? List.of() : List.copyOf(ways);
    }

    /** Build from the direction and per-way prices; the total is their marked-up sum. */
    public static TransferBreakdown of(Direction direction, List<WayPrice> ways) {
        return new TransferBreakdown(direction, ways, MarkedUpPrice.sum(ways.stream().map(WayPrice::price).toList()));
    }

    /**
     * Build from the direction and per-way <strong>NET</strong> inputs: each way's supplier net is marked up by its
     * own markup percentage, then summed. The transfer analogue of {@code ExcursionBreakdown.priced}.
     */
    public static TransferBreakdown priced(Direction direction, List<WayNet> wayNets) {
        List<WayPrice> ways = wayNets.stream()
                .map(net -> new WayPrice(net.leg(), MarkedUpPrice.of(net.net(), net.markupPercentage())))
                .toList();
        return of(direction, ways);
    }

    @Override
    public Money grandTotal() {
        return total.sales();
    }

    /** The supplier cost of the whole journey — the summed per-way NET. The transfer analogue of {@code ExcursionBreakdown.costTotal()}. */
    public Money costTotal() {
        return total.cost();
    }

    @Override
    public Currency currency() {
        return total.cost().currency();
    }

    public enum Direction {
        ONE_WAY,
        ROUND_TRIP
    }

    public enum Leg {
        OUTBOUND,
        RETURN
    }

    /** One leg's price. */
    public record WayPrice(Leg leg, MarkedUpPrice price) {
    }

    /** One leg's supplier NET price plus the platform markup to apply — the input to {@link #priced}. */
    public record WayNet(Leg leg, Money net, BigDecimal markupPercentage) {
    }
}
