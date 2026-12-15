package com.example.demo.cart.internal.order.application;

import com.example.demo.cart.internal.cart.domain.ExcursionCartItem;
import com.example.demo.cart.internal.cart.domain.TransferCartItem;
import com.example.demo.cart.internal.order.domain.FrozenLineGross;
import com.example.demo.cart.internal.order.domain.Order;
import com.example.demo.cart.internal.order.domain.OrderException;
import com.example.demo.cart.internal.order.domain.OrderItem;
import com.example.demo.cart.internal.order.domain.OrderRepository;
import com.example.demo.cart.internal.order.domain.OrderStatus;
import com.example.demo.cart.internal.external.CatalogGateway;
import com.example.demo.cart.CreditReservations;
import org.springframework.beans.factory.ObjectProvider;
import com.example.demo.cart.internal.external.CurrencyGateway;
import com.example.demo.cart.internal.external.PaymentsGateway;
import com.example.demo.cart.internal.external.PromocodeGateway;
import com.example.demo.shared.annotations.UseCase;
import com.example.demo.shared.domain.money.Currency;
import com.example.demo.shared.domain.money.Money;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.transaction.annotation.Transactional;

/**
 * The pay step: gate the order, freeze it, and open a payment session. Gates (all must pass or a typed error) —
 * the order is CHECKOUT and still valid, every item's booking fields are complete, and every item is still
 * bookable (the hard stale-item guard; a stale line → {@link OrderException.ItemsNotBookable}). Then the charge
 * total is computed in the payment currency (gross of the lines minus the frozen discount), the order is frozen
 * (a fresh {@value #PAY_MINUTES}-minute window handed to the cashier as {@code payUntil}), and the gateway session
 * is opened — its client secret is returned to the client (fed to Stripe's embedded checkout). All cross-module
 * reads / calls go through the {@code external} gateways.
 */
@UseCase
public class InitiatePaymentUseCase {

    /** The payment window handed to the gateway as {@code payUntil}. */
    public static final long PAY_MINUTES = 30;

    /** Reservation life beyond {@code payUntil} — covers webhook/clock skew before the claim self-expires. */
    private static final long RESERVATION_SLACK_MINUTES = 10;

    private final OrderRepository orders;
    private final PaymentsGateway payments;
    private final CatalogGateway catalog;
    private final CurrencyGateway currency;
    private final PromocodeGateway promocode;
    private final ObjectProvider<CreditReservations> credit;
    private final ObjectProvider<com.example.demo.catalog.SeatReservations> seatReservations;
    private final String frontendUrl;
    private final java.time.Clock clock;
    private final org.springframework.transaction.support.TransactionTemplate tx;

    InitiatePaymentUseCase(OrderRepository orders, PaymentsGateway payments, CatalogGateway catalog,
            CurrencyGateway currency, PromocodeGateway promocode,
            ObjectProvider<CreditReservations> credit,
            ObjectProvider<com.example.demo.catalog.SeatReservations> seatReservations,
            @Value("${app.frontend.url:}") String frontendUrl, java.time.Clock clock,
            org.springframework.transaction.PlatformTransactionManager txManager) {
        this.clock = clock;
        this.orders = orders;
        this.payments = payments;
        this.catalog = catalog;
        this.currency = currency;
        this.promocode = promocode;
        this.credit = credit;
        this.seatReservations = seatReservations;
        this.frontendUrl = frontendUrl;
        this.tx = new org.springframework.transaction.support.TransactionTemplate(txManager);
    }

    /**
     * Deliberately NOT one big {@code @Transactional} (A13): the Stripe calls — re-mounting an existing
     * session, opening a new one — happen with no pool connection held. The flow is three steps: a pricing
     * transaction (gates, lines, promo, credit — everything the charge amount depends on), the Stripe call
     * in the open, then a narrow freeze transaction that first PROVES the order is still the one the
     * session was opened for ({@code version} unchanged) — an edit in the gap means the session's amount no
     * longer matches, so the freeze refuses and the session is cancelled rather than mischarging.
     *
     * <p>A Stripe failure after the pricing transaction leaves a CHECKOUT order with its promo refreshed
     * and its credit held — both re-entrant by design (re-applying a promo overwrites, re-reserving credit
     * reports the standing hold), and an abandoned order drains through the ordinary expiry → release
     * lifecycle. Nothing is half-frozen, ever.
     */
    public Initiated execute(UUID orderId, UUID ownerId, String customerEmail) {
        // Re-entrant: the order is already frozen and still within its pay window (e.g. the customer refreshed the
        // embedded-checkout step) — re-mount the SAME Stripe session instead of opening a new one. The order read
        // is transactional; the Stripe question is asked outside. If Stripe no longer has an open session for it,
        // fall through to the gates, which reject re-paying a frozen order.
        String existingRef = tx.execute(status -> {
            Order order = orders.findByIdAndOwner(orderId, ownerId)
                    .orElseThrow(() -> new OrderException.NotFound(orderId));
            return order.status() == OrderStatus.AWAITING_PAYMENT && order.isValid(clock.instant())
                    ? order.paymentIntentRef() : null;
        });
        if (existingRef != null) {
            Optional<String> existing = payments.clientSecretFor(existingRef);
            if (existing.isPresent()) {
                return new Initiated(existing.get());
            }
        }

        Prepared prepared = tx.execute(status -> prepare(orderId, ownerId));
        if (prepared.completedWithoutCharge() != null) {
            return prepared.completedWithoutCharge();
        }

        Money amount = Money.of(prepared.charge(), prepared.payCurrency());
        Instant payUntil = clock.instant().plus(PAY_MINUTES, ChronoUnit.MINUTES);
        String successUrl = frontendUrl + "/checkout/return?order=" + prepared.reference();
        String cancelUrl = frontendUrl + "/checkout?order=" + prepared.reference();

        // The Stripe call, with no transaction open anywhere beneath it.
        return payments.openCheckout(orderId, prepared.reference(), amount, customerEmail, payUntil, successUrl,
                cancelUrl, prepared.lines()).fold(
                session -> {
                    try {
                        tx.executeWithoutResult(status ->
                                freezeForSession(orderId, ownerId, prepared, session.sessionId()));
                    } catch (RuntimeException e) {
                        // The session was opened for a charge the order no longer carries (or the freeze
                        // failed outright) — close it so a stale checkout tab cannot collect the wrong amount.
                        cancelQuietly(session.sessionId());
                        throw e;
                    }
                    return new Initiated(session.clientSecret());
                },
                failure -> {
                    throw new OrderException.NotReadyForPayment("payment gateway: " + failure.name());
                });
    }

    /** The freeze, re-proving the order is the one priced: same pre-payment state, same version. */
    private void freezeForSession(UUID orderId, UUID ownerId, Prepared prepared, String sessionId) {
        Order order = orders.findByIdAndOwner(orderId, ownerId)
                .orElseThrow(() -> new OrderException.NotFound(orderId));
        if (!payableFrom(order.status()) || !order.isValid(clock.instant())
                || order.version() != prepared.version()) {
            throw new OrderException.NotReadyForPayment(
                    "the order changed while the payment session was being opened — try again");
        }
        order.freezeForPayment(PAY_MINUTES, prepared.charge(), sessionId,
                new FrozenLineGross(prepared.lineGross()), clock.instant());
        orders.save(order);
    }

    /** The two states payment may enter from: instant checkout, or an on-request order the supplier confirmed. */
    private static boolean payableFrom(OrderStatus status) {
        return status == OrderStatus.CHECKOUT || status == OrderStatus.CONFIRMED;
    }

    private void cancelQuietly(String sessionId) {
        try {
            payments.cancelSession(sessionId);
        } catch (RuntimeException e) {
            // Best-effort: the session dies at payUntil on its own, and a payment through it lands in the
            // late-payment path. The customer-facing failure below matters more than this cleanup.
        }
    }

    /** The pricing transaction: gates, lines, promo, credit — everything the charge depends on. */
    private Prepared prepare(UUID orderId, UUID ownerId) {
        Order order = orders.findByIdAndOwner(orderId, ownerId)
                .orElseThrow(() -> new OrderException.NotFound(orderId));
        // CHECKOUT is the instant entry; CONFIRMED is the on-request entry after the supplier's yes — everything
        // downstream (FX, promo re-resolve, credit, Stripe, freeze) is the identical path.
        if (!payableFrom(order.status()) || !order.isValid(clock.instant())) {
            throw new OrderException.NotReadyForPayment("order is not in an editable, valid state");
        }
        if (!order.allItemsBookingComplete()) {
            throw new OrderException.NotReadyForPayment("some booking fields are incomplete");
        }

        List<UUID> stale = new ArrayList<>();
        List<PaymentsGateway.Line> lines = new ArrayList<>();
        Currency payCurrency = order.paymentCurrency();
        BigDecimal gross = BigDecimal.ZERO;
        // Re-resolving the promo as we walk the lines (order-shared A9, promocode A1). The code was validated when
        // the customer applied it, which can be hours before this; in between an admin may have deactivated it or
        // other orders may have taken its last slot. Re-checking here also recomputes the discount at the same rates
        // as the gross above, instead of leaving the charge to mix an apply-time and an initiate-time FX snapshot.
        String promoCode = order.promoCode();
        List<BigDecimal> promoEligibleLines = new ArrayList<>();
        List<PromoCandidate> promoCandidates = new ArrayList<>();
        UUID promoCodeId = null;
        int promoPercentage = 0;
        BigDecimal promoMaxDiscount = null;
        Currency promoCapCurrency = null;
        LocalDate today = com.example.demo.shared.domain.time.BusinessTime.today(clock);
        // Keyed by item id (not position): the same per-line figures are frozen on the order so fulfilment settles
        // from what the customer paid instead of re-converting at whatever the rates are when it runs.
        Map<UUID, BigDecimal> lineGross = new LinkedHashMap<>();
        List<LineClaim> seatClaims = new ArrayList<>();
        for (OrderItem line : order.items()) {
            if (line instanceof ExcursionCartItem excursion) {
                Optional<CatalogGateway.CardInfo> card = catalog.liveCard(excursion.getExcursion().excursionId());
                if (card.isEmpty()) {
                    stale.add(excursion.id());
                    continue;
                }
                seatClaims.add(new LineClaim(excursion.id(), excursion.getExcursion().slug(),
                        new com.example.demo.catalog.SeatReservations.Claim(excursion.id(),
                                excursion.getExcursion().excursionId(), excursion.getDeparture().date(),
                                excursion.getDeparture().timeSlot(), excursion.getParty().pax())));
                // Strict: this number is about to be charged. Best-effort conversion would relabel an unconverted
                // amount as the payment currency (an EGP 5000 line billed as USD 5000, or the reverse).
                BigDecimal lineAmount = currency.convertStrict(excursion.getBreakdown().grandTotal().amount(),
                        excursion.getBreakdown().currency(), payCurrency);
                gross = gross.add(lineAmount);
                lineGross.put(excursion.id(), lineAmount);
                lines.add(new PaymentsGateway.Line(card.get().slug(), Money.of(lineAmount, payCurrency)));

                if (promoCode != null) {
                    // Collected, not resolved: a code carrying a minimum spend has to be judged against the whole
                    // excursion basket, and that is not known until every line has been priced. Resolving here
                    // would test the floor against the first line alone and refuse baskets that clear it.
                    promoCandidates.add(new PromoCandidate(excursion.getDeparture().date(),
                            excursion.getDeparture().timeSlot(), card.get().supplierId(), lineAmount));
                }
            } else if (line instanceof TransferCartItem transfer) {
                BigDecimal lineAmount = currency.convertStrict(transfer.getBreakdown().grandTotal().amount(),
                        transfer.getBreakdown().currency(), payCurrency);
                gross = gross.add(lineAmount);
                lineGross.put(transfer.id(), lineAmount);
                lines.add(new PaymentsGateway.Line(null, Money.of(lineAmount, payCurrency)));
            }
        }
        if (!stale.isEmpty()) {
            throw new OrderException.ItemsNotBookable(stale);
        }

        // The HARD seat hold (docs/features/seat-reservation.md): serialize on the departure-days, drop any
        // claim a previous attempt of this order left, re-read what is genuinely still sellable, and only
        // then reserve — a concurrent initiation for the same seats blocks on the lock and its re-read sees
        // this one's committed claim. Before the promo/credit side effects, so a sold-out line costs nothing.
        reserveSeats(orderId, seatClaims);

        if (promoCode != null && !promoCandidates.isEmpty()) {
            // The basket the minimum spend is judged against: the priced, still-bookable excursion lines. A
            // line dropped as stale above is not part of what the customer is about to spend.
            BigDecimal basketTotal = promoCandidates.stream()
                    .map(PromoCandidate::lineAmount)
                    .reduce(BigDecimal.ZERO, BigDecimal::add);

            for (PromoCandidate candidate : promoCandidates) {
                var discount = promocode.excursionDiscount(promoCode, candidate.departureDate(),
                        candidate.timeSlot(), today, candidate.supplierId(), ownerId, basketTotal, payCurrency);
                if (discount.isSuccess()) {
                    PromocodeGateway.DiscountInfo info = discount.getSuccess().orElseThrow();
                    promoCodeId = info.promoCodeId();
                    promoPercentage = info.percentage();
                    promoMaxDiscount = info.maxDiscountAmount();
                    promoCapCurrency = info.capCurrency();
                    promoEligibleLines.add(candidate.lineAmount());
                }
            }
        }

        if (promoCode != null) {
            if (promoCodeId == null) {
                // The code no longer applies to any line. Charging full price silently would bill more than the
                // customer was shown, so fail and let them remove it and retry.
                throw new OrderException.NotReadyForPayment(
                        "promo code " + promoCode + " is no longer valid for this order");
            }
            order.applyPromo(promoCodeId, promoCode, promoPercentage, promoEligibleLines, promoMaxDiscount,
                    promoCapCurrency, clock.instant());
        }

        BigDecimal discount = order.discountTotal() == null ? BigDecimal.ZERO : order.discountTotal();
        BigDecimal subtotalAfterPromo = gross.subtract(discount).max(BigDecimal.ZERO);

        BigDecimal creditUsed = BigDecimal.ZERO;
        CreditReservations credits = credit.getIfAvailable();
        if (order.useCredit() && credits != null) {
            CreditReservations.Reservation held = credits.reserveFor(ownerId, orderId,
                    Money.of(subtotalAfterPromo, payCurrency), payCurrency);
            creditUsed = held.reserved().amount();
            if (creditUsed.signum() > 0) {
                order.applyCreditUsage(Money.of(creditUsed, payCurrency), clock.instant());
            }
        }

        BigDecimal charge = subtotalAfterPromo.subtract(creditUsed).max(BigDecimal.ZERO);

        if (charge.signum() == 0) {
            order.freezeForPayment(PAY_MINUTES, charge, "CREDIT-ONLY", new FrozenLineGross(lineGross), clock.instant());
            order.markPaid(Money.zero(payCurrency), clock.instant());
            // No redeem call: markPaid registers OrderEvent.Paid, and credit commits its own hold off that.
            // The old call also ran when useCredit was false — a 100% promo redeemed a hold nobody took.
            if (order.promoCodeId() != null) {
                promocode.recordRedemption(order.promoCodeId(), orderId, order.ownerId(),
                        order.discountTotal(), order.paymentCurrency());
            }
            orders.save(order);
            return Prepared.completed(new Initiated(null));
        }

        // The promo/credit changes commit with this transaction; the freeze happens in its own, after
        // Stripe answered. The saved version is the proof the freeze demands — flushed, because the version
        // a deferred save reports is one behind whenever this transaction dirtied the order (first credit
        // reservation, changed promo), and the freeze would then refuse and cancel every such session.
        Order saved = orders.saveAndFlush(order);
        return Prepared.awaitingSession(saved.version(), charge, payCurrency, saved.reference(),
                List.copyOf(lines), lineGross);
    }

    /** The gateway session's client secret — handed to Stripe's embedded checkout on the frontend. */
    public record Initiated(String clientSecret) {
    }

    /**
     * What the pricing transaction hands across the Stripe call: either an already-completed initiation
     * (the credit-only path never leaves the transaction) or the priced context the freeze must match.
     */
    private record Prepared(Initiated completedWithoutCharge, long version, BigDecimal charge,
            Currency payCurrency, String reference, List<PaymentsGateway.Line> lines,
            Map<UUID, BigDecimal> lineGross) {

        static Prepared completed(Initiated initiated) {
            return new Prepared(initiated, 0, null, null, null, null, null);
        }

        static Prepared awaitingSession(long version, BigDecimal charge, Currency payCurrency,
                String reference, List<PaymentsGateway.Line> lines, Map<UUID, BigDecimal> lineGross) {
            return new Prepared(null, version, charge, payCurrency, reference, lines, lineGross);
        }
    }

    /** A priced excursion line awaiting promo resolution, held until the whole basket total is known. */
    private record PromoCandidate(LocalDate departureDate, String timeSlot, UUID supplierId,
            BigDecimal lineAmount) {
    }

    /** One excursion line's seat claim, with the slug the availability re-read is addressed by. */
    private record LineClaim(UUID itemId, String slug, com.example.demo.catalog.SeatReservations.Claim claim) {
    }

    /**
     * Lock → drop own → re-read → reserve, inside the pricing transaction. Lines sharing one departure are
     * checked as a SUM — two 2-seat lines against 3 remaining must fail, though each fits alone. A refused
     * departure surfaces as {@link OrderException.ItemsNotBookable}, the same door a vanished card uses —
     * from the customer's side both mean "this line can no longer be bought as carted". No reservation SPI
     * on the classpath ⇒ the pre-epic soft-check behavior, unchanged.
     */
    private void reserveSeats(UUID orderId, List<LineClaim> lines) {
        com.example.demo.catalog.SeatReservations reservations = seatReservations.getIfAvailable();
        if (reservations == null || lines.isEmpty()) {
            return;
        }
        reservations.lock(lines.stream()
                .map(line -> new com.example.demo.catalog.SeatReservations.DepartureDay(
                        line.claim().excursionId(), line.claim().date()))
                .collect(java.util.stream.Collectors.toSet()));
        reservations.releaseForOrder(orderId);

        // Group by departure so multi-line orders claim against the remainder ONCE, not once per line.
        Map<String, Integer> wantedByDeparture = new LinkedHashMap<>();
        Map<String, LineClaim> sampleByDeparture = new LinkedHashMap<>();
        List<UUID> gone = new ArrayList<>();
        for (LineClaim line : lines) {
            String key = line.claim().excursionId() + "|" + line.claim().date() + "|" + line.claim().timeSlot();
            wantedByDeparture.merge(key, line.claim().seats(), Integer::sum);
            sampleByDeparture.putIfAbsent(key, line);
        }
        for (Map.Entry<String, Integer> departure : wantedByDeparture.entrySet()) {
            LineClaim sample = sampleByDeparture.get(departure.getKey());
            int remaining = catalog.remainingSeats(sample.slug(), sample.claim().date(),
                    sample.claim().timeSlot());
            if (departure.getValue() > remaining) {
                lines.stream()
                        .filter(line -> departure.getKey().equals(line.claim().excursionId() + "|"
                                + line.claim().date() + "|" + line.claim().timeSlot()))
                        .forEach(line -> gone.add(line.itemId()));
            }
        }
        if (!gone.isEmpty()) {
            throw new OrderException.ItemsNotBookable(gone);
        }
        reservations.reserve(orderId, lines.stream().map(LineClaim::claim).toList(),
                clock.instant().plus(PAY_MINUTES + RESERVATION_SLACK_MINUTES, ChronoUnit.MINUTES));
    }
}
