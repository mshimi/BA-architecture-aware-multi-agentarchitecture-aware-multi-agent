package com.example.demo.cart;

import com.example.demo.shared.domain.money.Money;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

/**
 * The frozen, settled snapshot of a PAID order — everything fulfilment needs to mint one booking per line,
 * with no reach into the cart module's aggregates. Money is already settled per line ({@code sales} = the
 * line's share of the charge after the promo discount; {@code netSales} = sales net of the processor-fee
 * share; {@code creditApplied} = how much of that was store credit rather than cash), and the
 * {@code supplierId} is resolved cart-side. The service payloads are the same frozen value
 * objects the cart items persist ({@link ExcursionBreakdown}, {@link TransferWay}, {@link BookingFields}, …),
 * so the booking aggregates freeze identical data to before.
 */
public record PaidOrder(UUID orderId, String reference, UUID ownerId, String paymentIntentRef,
        List<Item> items) {

    public PaidOrder {
        items = items == null ? List.of() : List.copyOf(items);
    }

    /** One purchased line with its settled money and resolved supplier. Sealed for exhaustive dispatch. */
    public sealed interface Item permits ExcursionItem, TransferItem {

        /** The shared cart-item row id — becomes the booking's {@code orderItemId}. */
        UUID itemId();

        /** The supplier serving this line, or {@code null} when it could not be resolved (assigned later by ops). */
        UUID supplierId();

        /** The settled line sales in the charge currency (gross share minus the promo-discount share). */
        Money sales();

        /** {@link #sales()} net of this line's processor-fee share. */
        Money netSales();

        /**
         * How much of {@link #sales()} the customer paid with store credit rather than cash.
         *
         * <p>Frozen on the booking because a cancellation months later has to know it. Without it, refunding a
         * booking that a goodwill gift helped pay for mints refundable cash-back — laundering money that could
         * only ever be spent into money the customer can demand. Reversal needs the figure that was true at
         * payment, and the lots it drew on will have been split and re-split by then.
         *
         * <p>It does <strong>not</strong> reduce {@link #sales()}: what the customer is owed on cancellation
         * cannot depend on how they funded it.
         */
        Money creditApplied();
    }

    /** A purchased excursion line — the frozen service data an {@code ExcursionBooking} freezes. */
    public record ExcursionItem(UUID itemId, UUID supplierId, Money sales, Money netSales, Money creditApplied,
            UUID excursionId, String excursionSlug, LocalDate departureDate, String timeSlot,
            /** The IANA zone {@code departureDate} + {@code timeSlot} are wall time in, frozen when priced. */
            String zoneId,
            Party party, ExcursionBreakdown breakdown, PickupSnapshot pickup,
            CancellationSnapshot cancellationPolicy, BookingFields bookingFields,
            /** ON-REQUEST: whether this line was supplier-confirmed before payment (frozen at add-to-cart). */
            boolean onRequest,
            /**
             * When the supplier's yes was recorded — non-null exactly when the order travelled the request
             * branch, so fulfilment can seed the trip's supplier state as already ACCEPTED (the conversation
             * happened before the money moved). Null on every instant purchase.
             */
            java.time.Instant supplierAcceptedAt) implements Item {
    }

    /** A purchased transfer line — the frozen service data a {@code TransferBooking} freezes. */
    public record TransferItem(UUID itemId, UUID supplierId, Money sales, Money netSales, Money creditApplied,
            TransferBreakdown.Direction direction, List<TransferWay> ways,
            TransferBreakdown breakdown, BookingFields transferFields, Party party) implements Item {

        public TransferItem {
            ways = ways == null ? List.of() : List.copyOf(ways);
        }
    }
}
