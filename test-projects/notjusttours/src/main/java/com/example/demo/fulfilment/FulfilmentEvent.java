package com.example.demo.fulfilment;

import com.example.demo.shared.domain.money.Money;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import java.util.UUID;


public sealed interface FulfilmentEvent {

    /** The booking everything refers to, by the reference the world knows it under. */
    String reference();

    /** How cancellation money was decided. */
    enum CancellationKind {
        AS_PER_POLICY,
        SPECIAL_CONDITION
    }

    /** In what capacity an actor moved something. */
    enum Role {
        CUSTOMER,
        ADMIN,
        SUPPLIER,
        SYSTEM
    }

    /** The kinds of place a pickup or drop-off happens at — the contract's own copy, like every enum here. */
    enum LocationKind {
        HOTEL,
        AIRPORT,
        PORT,
        RESTAURANT
    }

    /** How far the conversation with a service's supplier has got — the contract's own copy. */
    enum SupplierStatus {
        DRAFT,
        SENT,
        INFORMED,
        ACCEPTED,
        DECLINED
    }

    /**
     * A booking came into being from a paid order line — the module's first fact about it, carrying what
     * finance posts straight off: the settled sales (gross and net of the processor fee) in the charge
     * currency, and one cost line per service — each supplier accrues in their own currency, so the costs are
     * never a single summed figure.
     */
    record BookingCreated(String reference, UUID bookingId, UUID orderId,

            /**
             * The order's public reference ({@code ORD-XXXXXX}) — the Stripe transaction's description and
             * metadata carry it. One transaction settles every booking of the order.
             */
            String orderReference,

            /** The cart line this booking was minted from. */
            UUID orderItemId,

            UUID ownerId, String kind,

            /** What the customer paid for this booking, gross. */
            Money sales,

            /** The same, net of the processor's fee share. */
            Money netSales,

            /**
             * {@code netSales} restated in EUR at the processor's own settlement rate — what will actually
             * reach the company account for this booking. A recorded fact, never computed from a rate table;
             * {@code null} where no settlement was readable at minting.
             */
            BigDecimal netSalesEur,

            /**
             * How much of {@code sales} came off the customer's credit balance rather than a card.
             *
             * <p>Finance needs it to post the right figure: on a booking of 100 with 40 in credit, 98.20 did
             * not arrive — 58.20 did, and the other 40 extinguished a liability already on the books. It read
             * identically to a card-funded booking before this, on every credit-funded booking ever made.
             */
            Money creditApplied,

            /** The payment that settled it, in the payment module's terms. */
            String paymentId,

            /** When the booking was minted — the moment its money existed at Stripe. */
            Instant createdAt,

            /** One accrual per service — its supplier and what they are owed, in their currency. */
            List<CostLine> costs) implements FulfilmentEvent {

        public BookingCreated {
            costs = costs == null ? List.of() : List.copyOf(costs);
        }
    }

    /**
     * One service's supplier cost, in <strong>that supplier's own currency</strong>.
     *
     * <p>Shared by every event that carries costs, because a cost line means the same thing wherever it
     * appears: this service, this company, this much. Summing lines across suppliers is refused everywhere —
     * two companies invoicing in two currencies do not add up, and a single figure would be a rate somebody
     * invented.
     *
     * @param supplierId who is owed. May be {@code null} on {@link BookingCreated}, where ops has not yet
     *                   assigned one; never null on {@link BookingClosed}, which is what closing guarantees.
     */
    record CostLine(UUID serviceId, UUID supplierId, Money cost) {
    }

    /**
     * A booking is finished with, and its money is final.
     *
     * <p><strong>The handover.</strong> Reservation has confirmed everything was delivered, every price is
     * settled and every supplier agreed; from here the booking belongs to accounting. So this event carries
     * the whole answer rather than a notification to go and look it up: the figures as they stood at the
     * moment of closing, which is the only version accounting will ever act on.
     *
     * <p>Carried rather than fetched for a reason that only shows up later. This is delivered asynchronously
     * and redelivered on failure — possibly after the booking has been reopened and closed again at different
     * figures. A handler that went and read the booking would then post today's numbers under an old closure;
     * a snapshot posts what was true when it happened, however late it arrives.
     *
     * <p>Everything a booking's money needs is here, so nothing has to be asked of another module: what the
     * customer paid (gross and net of the processor's cut), how much of it was settled with store credit
     * rather than cash, and what each supplier is owed in their own currency.
     */
    record BookingClosed(String reference, UUID bookingId, UUID orderId,

            /**
             * The order's public reference ({@code ORD-XXXXXX}) — the Stripe transaction's description and
             * metadata carry it, so it is how a person matches this money to the dashboard. One transaction
             * settles every booking of the order.
             */
            String orderReference,

            /** The cart line this booking was minted from. */
            UUID orderItemId,

            /** The processor payment that settled it (the checkout-session id), in the payment module's terms. */
            String paymentId,

            UUID ownerId, String kind,

            /** What the customer pays for this booking, as finally agreed — cancellations and all. */
            Money sales,

            /** The same, net of the processor's fee share. */
            Money netSales,

            /**
             * {@code netSales} restated in EUR at the processor's own settlement rate — what actually reaches
             * the company account for this booking. A recorded fact carried off the booking, never computed
             * from a rate table; {@code null} where the booking closed without one recorded.
             */
            BigDecimal netSalesEur,

            /**
             * How much of {@code sales} came off the customer's credit balance rather than a card.
             *
             * <p>Not revenue received: it extinguished a liability that was already on the books. Cash is
             * {@code netSales} less this, and posting the two as one figure overstates every credit-funded
             * booking.
             */
            Money creditApplied,

            /** One per service — its supplier and what they are owed, in their currency. Never empty. */
            List<CostLine> costs,

            Instant closedAt,

            /** Who closed it — {@code null} only where the system did. */
            UUID closedBy) implements FulfilmentEvent {

        public BookingClosed {
            costs = costs == null ? List.of() : List.copyOf(costs);
        }
    }

    /**
     * A closed booking went back into play — the figures accounting was handed at closing are no longer
     * final. Whatever accounting derived from the closure (a collectable revenue) must be withdrawn; a later
     * {@link BookingClosed} hands the booking over again at whatever the figures then are.
     *
     * <p>Deliberately thin: there are no final figures to carry, because the whole point is that the figures
     * stopped being final. {@code at} lets a handler order this against a closure's {@code closedAt} when
     * redelivery brings them out of order.
     */
    record BookingReopened(String reference, UUID bookingId, Instant at,

            /** Who reopened it — {@code null} only where the system did. */
            UUID by) implements FulfilmentEvent {
    }

    /**
     * The booking was frozen for good — accounting paid against its figures, or a dispute pinned them.
     * Terminal by definition, so this fires at most once per booking.
     *
     * <p><strong>Reacts: the audit trail</strong> ({@code admin} module, since 2026-09-06) — exactly the
     * consumer this hook was written for: a permanent freeze is the kind of act whose who-and-when belongs
     * in a trail outside this module.
     */
    record BookingBlocked(String reference, UUID bookingId, Instant at,

            /** Who froze it — {@code null} only where the system did (finance's pay-out freeze). */
            UUID by) implements FulfilmentEvent {
    }

    /**
     * Ops moved the conversation with the supplier running one service (trip or ride alike) — sent, informed,
     * accepted, declined, or reset to draft.
     *
     * <p><strong>Nothing reacts yet</strong> — the supplier-portal epic's hook. Until it lands, telling the
     * supplier remains the caller's job (out of band), exactly as the actions table records; this event is
     * what lets a portal or an outbox pick that job up without another schema change.
     */
    record SupplierStateMoved(String reference, UUID bookingId, UUID serviceId,

            /** The company being talked to — {@code null} while none is assigned. */
            UUID supplierId,
            SupplierStatus to, Instant at,

            /** Who moved it — {@code null} only where the system did. */
            UUID by) implements FulfilmentEvent {
    }

    /**
     * One traveller's answer on a booking field was corrected — a misspelt surname, a wrong passport number.
     *
     * <p><strong>Nothing reacts yet</strong> — the hook for a manifest-refresh or audit-trail consumer; the
     * corrected value itself is not carried (it is personal data, and the record is the booking).
     */
    record BookingFieldAnswered(String reference, UUID serviceId, Instant at) implements FulfilmentEvent {
    }

    /**
     * The moved pickup time was seen and handled — the booking stops reading as adjusted, and the
     * "tell the customer again" queue clears. Fires only when the flag actually cleared: a double-clicked
     * queue answers "was already so" and announces nothing.
     *
     * <p><strong>Nothing reacts yet</strong> — an ops-dashboard consumer's hook.
     */
    record PickupChangeAcknowledged(String reference, UUID serviceId, Instant at) implements FulfilmentEvent {
    }

    /**
     * Money on one service was restated — a renegotiated rate, a corrected figure. {@code movedSales} /
     * {@code movedCost} say which side; any debt to the customer travels SEPARATELY as
     * {@link CustomerOwedMoney} (a debt is a fact of its own, with its own consumer).
     *
     * <p><strong>Reacts: the audit trail</strong> ({@code admin} module) — the consumer this event was
     * written for, which is also why it finally carries {@code by}: restated money is exactly the act
     * whose who-and-when belongs in a trail, and for a month the event knew the when but not the who.
     */
    record MoneyAdjusted(String reference, UUID serviceId, boolean movedSales, boolean movedCost,
            UUID by, Instant at) implements FulfilmentEvent {
    }

    /**
     * A customer is owed money back.
     *
     * <p>One event for every reason, because what happens next is identical in all of them: the customer's
     * credit account takes it. Six events — cancelled, pickup dropped, ride cancelled, compensated, sales
     * reduced, no-show waived — would be six identical handlers.
     *
     * <p>It names the FACT rather than the mechanism. The event it replaces was called
     * {@code RefundOwedAsCredit}, which was fulfilment deciding another module's policy: whether money owed
     * becomes store credit or goes back to a card is credit's business, and one day it may be both.
     *
     * <p><strong>Published per SERVICE, not per booking.</strong> That is what dissolves the mixed-currency
     * hole: a transfer booking whose rides refund in different currencies used to sum them, find no single
     * figure, and raise <em>nothing at all</em> — money was owed and the system said so to no one. One event
     * per settled ride means two events in two currencies, which is exactly what a credit account already
     * holds.
     */
    record CustomerOwedMoney(

            /**
             * Identifies this debt, and nothing else.
             *
             * <p>Minted once, when the event is registered, so it survives redelivery — the payload is
             * serialized at publication and replayed byte for byte. It is the idempotency key credit needs
             * and the reason a replayed event grants nothing twice. Its predecessor had no such field.
             */
            UUID owedId,

            String reference,
            UUID bookingId,

            /**
             * The order that bought the booking — what credit needs to find the lots that funded it.
             *
             * <p>The spend is recorded against the order, not the booking: bookings do not exist yet when the
             * payment lands. {@code null} on a booking minted before the link was stored, which reverses by
             * minting a fresh lot, as every cancellation did before this.
             */
            UUID orderId,

            /** Which trip or ride. Never null — this is what makes per-service publication work. */
            UUID serviceId,

            /** The customer to make good. */
            UUID ownerId,

            /** Always positive, in the currency they were charged for this service. */
            Money amount,

            /**
             * How much of {@code amount} they originally paid in store credit — zero when they paid by card
             * alone.
             *
             * <p>Carried so credit can put a spend back onto the lots that funded it, keeping their expiry
             * and their refundability, instead of minting a fresh lot. Without it, cancelling a booking a
             * gift helped pay for quietly turns non-refundable goodwill into refundable cash.
             */
            Money ofWhichWasCredit,

            Reason reason,

            UUID by,
            String note,
            Instant at) implements FulfilmentEvent {

        /** Why the money is owed. A listener switches on this only if it cares; most do not. */
        public enum Reason {

            /** The whole booking was called off. */
            CANCELLATION,

            /** Only the hotel pickup was dropped; the excursion stands. */
            PICKUP_CANCELLATION,

            /** One drive of several was called off. */
            RIDE_CANCELLATION,

            /** A complaint settled, a promise not kept — decided by a person, not by a policy. */
            COMPENSATION,

            /** What the service costs was restated downward after it was paid for. */
            SALES_REDUCED,

            /**
             * The service ran, the customer did not come, and a person granted money back anyway — the
             * decided half of a no-show settlement. Rare on purpose: the default of a no-show is that the
             * customer keeps paying, so this fires only when the operator typed a refund figure.
             */
            NO_SHOW_REFUND
        }
    }
}
