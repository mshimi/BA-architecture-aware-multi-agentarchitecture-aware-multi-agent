package com.example.demo.cart.internal.order.application;

import com.example.demo.cart.internal.cart.domain.CartConfigRepository;
import com.example.demo.cart.internal.cart.domain.CartItem;
import com.example.demo.cart.internal.cart.domain.CartItemRepository;
import com.example.demo.cart.internal.order.domain.Order;
import com.example.demo.cart.internal.order.domain.OrderException;
import com.example.demo.cart.internal.order.domain.OrderRepository;
import com.example.demo.shared.annotations.UseCase;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.springframework.transaction.annotation.Transactional;

/**
 * Records the supplier's answer to a booking request — <strong>admin-mediated in v1</strong>
 * (docs/features/on-request-booking.md §6.6): the supplier participates by email and ops enters the answer,
 * exactly how supplier status is entered in fulfilment today. Written so the v2 supplier portal only adds a
 * controller and a supplier-scoped query in front of the same two methods.
 *
 * <p><strong>Accept</strong>: CONFIRMATION_REQUESTED → CONFIRMED, opening the configured pay-after-yes window;
 * the item holds are renewed to cover it (plus payment's own window on top — the customer must still be able to
 * start a payment session at the last minute). <strong>Decline</strong>: CONFIRMATION_REQUESTED → DECLINED,
 * terminal; the items release when their holds lapse. Both stamp who answered and the optional note. The
 * customer-facing mails ride the events the aggregate raises.
 */
@UseCase
public class AnswerBookingRequestUseCase {

    private final OrderRepository orders;
    private final CartItemRepository cartItems;
    private final CartConfigRepository config;
    private final java.time.Clock clock;

    AnswerBookingRequestUseCase(OrderRepository orders, CartItemRepository cartItems, CartConfigRepository config,
            java.time.Clock clock) {
        this.orders = orders;
        this.cartItems = cartItems;
        this.config = config;
        this.clock = clock;
    }

    /** The widest pay window an accept may grant — a bound against a typo, not a policy (30 days). */
    static final int MAX_PAY_WINDOW_HOURS = 720;

    /**
     * The supplier said yes — open the customer's pay window. {@code by} is who recorded it (admin email);
     * {@code payWindowHours} is the deadline the admin grants for the payment (owner decision: the admin
     * sets it per accept — a spot held for a trip tomorrow deserves a shorter clock than one next month).
     * Null falls back to the configured default; past the deadline the ordinary expiry sweep stamps the
     * order EXPIRED and the supplier gets the lapse notice — nothing new to build for the auto-expiry.
     */
    @Transactional
    public void accept(UUID orderId, Integer payWindowHours, String note, String by) {
        if (payWindowHours != null && (payWindowHours < 1 || payWindowHours > MAX_PAY_WINDOW_HOURS)) {
            throw new OrderException.RequestNotAllowed(orderId,
                    "the payment window must be between 1 and " + MAX_PAY_WINDOW_HOURS + " hours");
        }
        Order order = orders.findById(orderId)
                .orElseThrow(() -> new OrderException.NotFound(orderId));
        Instant now = clock.instant();
        long hours = payWindowHours != null ? payWindowHours
                : config.findActiveOrDefault().payAfterConfirmationHours();
        long confirmedMinutes = hours * 60L;
        order.acceptRequest(confirmedMinutes, note, by, now);

        // The lines must outlive the pay window, or they would drop out of the order the customer is about to
        // pay for. + the payment window itself: starting a session at the deadline still needs held items.
        long holdMinutes = confirmedMinutes + InitiatePaymentUseCase.PAY_MINUTES;
        List<CartItem> held = order.items().stream()
                .filter(CartItem.class::isInstance)
                .map(CartItem.class::cast)
                .toList();
        held.forEach(item -> item.renewHold(holdMinutes, now));
        cartItems.saveAll(held);

        orders.save(order);
    }

    /** The supplier said no — terminal, nothing charged; the note carries their reason to the customer mail. */
    @Transactional
    public void decline(UUID orderId, String note, String by) {
        Order order = orders.findById(orderId)
                .orElseThrow(() -> new OrderException.NotFound(orderId));
        Instant now = clock.instant();
        order.declineRequest(note, by, now);
        releaseLines(order, now);
        orders.save(order);
    }

    /**
     * A closed request's lines leave the cart for good: their holds were renewed to outlive the conversation,
     * so without this they would POP BACK into the cart the moment the order goes terminal — a declined
     * booking re-offering itself. Soft-removed (the row survives as the order's history); the after-commit
     * removal listener finds no active holder and does nothing.
     */
    static void releaseLines(Order order, Instant now) {
        order.items().stream()
                .filter(CartItem.class::isInstance)
                .map(CartItem.class::cast)
                .forEach(item -> item.remove(now));
    }
}
