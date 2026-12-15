package com.example.demo.fulfilment.internal.domain.excursion;

import com.example.demo.fulfilment.internal.domain.money.MarkedUpPrice;
import com.example.demo.shared.domain.money.Money;
import java.util.List;

/**
 * How the excursion's own price was built — a line per traveller, the offer that came off, and what was left.
 * The transfer is not in here; it has its own breakdown.
 *
 * <p>A record because it is stored as JSONB.
 */
public record TripBreakdown(

        /** One priced line per traveller, or a single group line for a private trip. */
        List<PaxLine> paxLines,

        /** The saving that came off — {@code null} when there was no offer. */
        MarkedUpPrice offer,

        /** What the customer pays for the excursion — the lines less the offer. */
        Money total) {

    public TripBreakdown {
        paxLines = paxLines == null ? List.of() : List.copyOf(paxLines);
    }

    public static TripBreakdown of(List<PaxLine> paxLines, MarkedUpPrice offer, Money total) {
        return new TripBreakdown(paxLines, offer, total);
    }

    /** One priced traveller — the child's age only for a {@link PaxType#CHILD}. */
    public record PaxLine(PaxType type, Integer age, MarkedUpPrice price) {

        public static PaxLine of(PaxType type, Integer age, MarkedUpPrice price) {
            return new PaxLine(type, age, price);
        }
    }

    /** Who a priced line is for. */
    public enum PaxType {

        ADULT,

        CHILD,

        /** The whole party of a private excursion, priced as one. */
        GROUP
    }
}
