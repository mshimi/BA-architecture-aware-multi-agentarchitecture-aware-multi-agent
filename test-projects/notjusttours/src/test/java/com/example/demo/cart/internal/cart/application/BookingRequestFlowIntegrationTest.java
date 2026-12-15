package com.example.demo.cart.internal.cart.application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.example.demo.cart.RequestedOrder;
import com.example.demo.cart.RequestedOrders;
import com.example.demo.cart.internal.cart.domain.ExcursionCartItem;
import com.example.demo.cart.internal.order.application.AnswerBookingRequestUseCase;
import com.example.demo.cart.internal.order.application.CancelBookingRequestUseCase;
import com.example.demo.cart.internal.order.application.CheckoutCartUseCase;
import com.example.demo.cart.internal.order.application.SubmitBookingRequestUseCase;
import com.example.demo.cart.internal.order.domain.Order;
import com.example.demo.cart.internal.order.domain.OrderException;
import com.example.demo.cart.internal.order.domain.OrderRepository;
import com.example.demo.cart.internal.order.domain.OrderStatus;
import com.example.demo.cart.internal.shared.OwnerType;
import com.example.demo.catalog.internal.domain.excursion.ExcursionType;
import com.example.demo.catalog.internal.domain.excursion.transfer.TransferRequirement;
import com.example.demo.shared.domain.money.Currency;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.transaction.annotation.Transactional;

/**
 * The ON-REQUEST order lifecycle end to end (docs/features/on-request-booking.md §4): submit opens the answer
 * window, accept opens the pay window (payment may then enter from CONFIRMED), decline is terminal, expiry of
 * a CONFIRMED order is the lapse, and the gates refuse an instant order or a foreign owner. Rides the same
 * pricing fixture as the checkout tests.
 */
class BookingRequestFlowIntegrationTest extends CartPricingFixtures {

    @Autowired
    CheckoutCartUseCase checkout;

    @Autowired
    SubmitBookingRequestUseCase submit;

    @Autowired
    AnswerBookingRequestUseCase answer;

    @Autowired
    CancelBookingRequestUseCase cancel;

    @Autowired
    OrderRepository orders;

    @Autowired
    com.example.demo.cart.internal.cart.domain.CartItemRepository cartItems;

    @Autowired
    RequestedOrders requestedOrders;

    private final UUID customer = UUID.randomUUID();

    private UUID checkoutRequestOrder(String title) {
        UUID id = seedExcursion(title, ExcursionType.SHARED, TransferRequirement.OPTIONAL, null);
        openDailySchedule(id);
        adultRule(id, "50.00");
        attachCancellation(id);
        markOnRequest(id);
        makeLive(id);
        ExcursionCartItem item = addAndLoadItem(
                command(customer, OwnerType.CUSTOMER, slug(title), DEPARTURE, SLOT, null, 1, List.of()));
        assertThat(item.onRequest()).isTrue();
        return checkout.execute(new CheckoutCartUseCase.Command(customer, List.of(item.id()), Currency.EUR))
                .primary().orderId();
    }

    @Test
    @Transactional
    void submitMovesTheOrderIntoTheAnswerWindowAndSnapshotsIt() {
        UUID orderId = checkoutRequestOrder("Req Submit");

        submit.execute(orderId, customer);
        // Flush explicitly: the rolled-back test transaction would otherwise never send the UPDATE, and the
        // database's status CHECK constraint would go unexercised — exactly how the too-narrow V1 constraint
        // slipped past this suite the first time (fixed in V9).
        em.flush();

        Order order = orders.findById(orderId).orElseThrow();
        assertThat(order.status()).isEqualTo(OrderStatus.CONFIRMATION_REQUESTED);
        assertThat(order.requestedAt()).isNotNull();
        assertThat(order.answerUntil()).isAfter(Instant.now());
        assertThat(order.isValid(Instant.now())).isTrue();
        // The item hold was renewed to cover the answer window — it must not drop out mid-conversation.
        assertThat(order.items().get(0))
                .isInstanceOfSatisfying(ExcursionCartItem.class,
                        item -> assertThat(item.validUntil()).isAfter(Instant.now().plusSeconds(3600)));

        // …but the CART no longer shows it (owner decision): a submitted request is with the supplier,
        // not in the cart — it may be confirmed or it may not, and either way the cart is not where it lives.
        assertThat(cartItems.findAllActiveByOwner(customer, OwnerType.CUSTOMER)).isEmpty();

        RequestedOrder snapshot = requestedOrders.snapshot(orderId).orElseThrow();
        assertThat(snapshot.status()).isEqualTo("CONFIRMATION_REQUESTED");
        assertThat(snapshot.lines()).hasSize(1);
        assertThat(snapshot.lines().get(0).excursionSlug()).isEqualTo("req-submit");
        assertThat(snapshot.lines().get(0).supplierId()).isNotNull();

        // The admin work list runs its own native SQL (fetch join + pending-first CASE sort) — execute it
        // against the real database, where a DISTINCT/ORDER BY mismatch once slipped past every other test.
        em.clear();
        assertThat(orders.findBookingRequests())
                .anySatisfy(request -> {
                    assertThat(request.id()).isEqualTo(orderId);
                    assertThat(request.items()).hasSize(1); // the fetch join actually loaded the lines
                });
    }

    @Test
    @Transactional
    void acceptOpensThePayWindowAndPaymentMayEnterFromConfirmed() {
        UUID orderId = checkoutRequestOrder("Req Accept");
        submit.execute(orderId, customer);

        // A nonsense window is refused before anything moves (a typo must not grant a year, or nothing).
        assertThatThrownBy(() -> answer.accept(orderId, 0, null, "ops@example.com"))
                .isInstanceOf(OrderException.RequestNotAllowed.class);
        assertThatThrownBy(() -> answer.accept(orderId, 10_000, null, "ops@example.com"))
                .isInstanceOf(OrderException.RequestNotAllowed.class);

        // The admin grants the payment deadline per accept (owner decision) — 6 hours here, not the default.
        answer.accept(orderId, 6, "boat has space", "ops@example.com");
        em.flush(); // exercise the status CHECK constraint (see the submit test)

        Order order = orders.findById(orderId).orElseThrow();
        assertThat(order.status()).isEqualTo(OrderStatus.CONFIRMED);
        assertThat(order.confirmedUntil()).isAfter(Instant.now().plusSeconds(5 * 3600L))
                .isBefore(Instant.now().plusSeconds(7 * 3600L)); // ≈ now + the granted 6h
        assertThat(order.answeredBy()).isEqualTo("ops@example.com");
        assertThat(order.isValid(Instant.now())).isTrue();

        // The whole conversation stays out of the cart: hidden while CONFIRMED…
        assertThat(cartItems.findAllActiveByOwner(customer, OwnerType.CUSTOMER)).isEmpty();

        // The freeze accepts CONFIRMED as an entry state — the on-request pay path (§4).
        order.freezeForPayment(30, new java.math.BigDecimal("75.00"), "cs_req_1", null, Instant.now());
        assertThat(order.status()).isEqualTo(OrderStatus.AWAITING_PAYMENT);
        orders.save(order);
        em.flush();

        // …and STILL hidden while the Stripe session is open: an instant checkout's AWAITING_PAYMENT keeps
        // its items visible (walk-back), but a request-order's left the cart at submit and never returns.
        assertThat(cartItems.findAllActiveByOwner(customer, OwnerType.CUSTOMER)).isEmpty();
    }

    @Test
    @Transactional
    void declineIsTerminalAndKeepsTheNote() {
        UUID orderId = checkoutRequestOrder("Req Decline");
        submit.execute(orderId, customer);

        answer.decline(orderId, "fully booked", "ops@example.com");
        em.flush(); // exercise the status CHECK constraint (see the submit test)

        Order order = orders.findById(orderId).orElseThrow();
        assertThat(order.status()).isEqualTo(OrderStatus.DECLINED);
        assertThat(order.answerNote()).isEqualTo("fully booked");
        assertThat(order.isValid(Instant.now())).isFalse();
        // The declined lines do NOT pop back into the cart — their (still-running) holds were released.
        assertThat(cartItems.findAllActiveByOwner(customer, OwnerType.CUSTOMER)).isEmpty();
        // Terminal: neither answering again nor submitting again is legal.
        assertThatThrownBy(() -> answer.accept(orderId, null, null, "ops@example.com"))
                .isInstanceOf(OrderException.NotEditable.class);
    }

    @Test
    @Transactional
    void submittingAnInstantOrderIsRefused() {
        UUID id = seedExcursion("Req Instant", ExcursionType.SHARED, TransferRequirement.OPTIONAL, null);
        openDailySchedule(id);
        adultRule(id, "50.00");
        attachCancellation(id);
        makeLive(id);
        ExcursionCartItem item = addAndLoadItem(
                command(customer, OwnerType.CUSTOMER, slug("Req Instant"), DEPARTURE, SLOT, null, 1, List.of()));
        UUID orderId = checkout.execute(
                new CheckoutCartUseCase.Command(customer, List.of(item.id()), Currency.EUR)).primary().orderId();

        assertThatThrownBy(() -> submit.execute(orderId, customer))
                .isInstanceOf(OrderException.RequestNotAllowed.class);
    }

    @Test
    @Transactional
    void aForeignOwnerCannotSubmit() {
        UUID orderId = checkoutRequestOrder("Req Foreign");

        assertThatThrownBy(() -> submit.execute(orderId, UUID.randomUUID()))
                .isInstanceOf(OrderException.NotFound.class);
    }

    @Test
    @Transactional
    void theCustomerMayWithdrawBeforeAndAfterTheYes() {
        // Before the answer: CONFIRMATION_REQUESTED → CANCELLED.
        UUID first = checkoutRequestOrder("Req Withdraw One");
        submit.execute(first, customer);
        cancel.execute(first, customer);
        em.flush(); // exercise the widened status CHECK (V11)
        assertThat(orders.findById(first).orElseThrow().status()).isEqualTo(OrderStatus.CANCELLED);
        // The withdrawn line does not resurface in the cart either.
        assertThat(cartItems.findAllActiveByOwner(customer, OwnerType.CUSTOMER)).isEmpty();

        // After the supplier's yes but before paying: CONFIRMED → CANCELLED (until money moves,
        // the booking is the customer's to walk away from).
        UUID second = checkoutRequestOrder("Req Withdraw Two");
        submit.execute(second, customer);
        answer.accept(second, null, null, "ops@example.com"); // no hours → the configured default window
        cancel.execute(second, customer);
        em.flush();
        assertThat(orders.findById(second).orElseThrow().status()).isEqualTo(OrderStatus.CANCELLED);

        // Terminal: cancelling again (or answering) is a conflict, and a foreign owner never could.
        assertThatThrownBy(() -> cancel.execute(second, customer))
                .isInstanceOf(OrderException.NotEditable.class);
        assertThatThrownBy(() -> cancel.execute(first, UUID.randomUUID()))
                .isInstanceOf(OrderException.NotFound.class);
    }

    @Test
    @Transactional
    void saveAndFlushReportsTheVersionTheFreezeWillSee() {
        UUID orderId = checkoutRequestOrder("Req Version Proof");
        Order order = orders.findById(orderId).orElseThrow();
        long before = order.version();

        // What payment's pricing step does when store credit (partially) applies: dirty the order, save it,
        // and hand the version to the freeze transaction as proof the order is unchanged. A deferred save
        // reports the PRE-flush version — one behind the committed row — and the freeze then refused and
        // cancelled every partial-credit session it had just opened. The flushed save reports the real one.
        order.applyCreditUsage(com.example.demo.shared.domain.money.Money.of(
                new java.math.BigDecimal("10.00"), Currency.EUR), Instant.now());
        Order saved = orders.saveAndFlush(order);

        assertThat(saved.version()).isEqualTo(before + 1);
    }

    @Test
    @Transactional
    void expiringAConfirmedOrderIsTheLapse() {
        UUID orderId = checkoutRequestOrder("Req Lapse");
        submit.execute(orderId, customer);
        answer.accept(orderId, null, null, "ops@example.com");

        Order order = orders.findById(orderId).orElseThrow();
        order.expire(); // what the sweep does when confirmedUntil passes — raises Expired + RequestLapsed
        orders.save(order);
        em.flush(); // exercise the status CHECK constraint across CONFIRMED → EXPIRED

        assertThat(orders.findById(orderId).orElseThrow().status()).isEqualTo(OrderStatus.EXPIRED);
        // The snapshot survives expiry, so the lapse mail can still describe the request.
        assertThat(requestedOrders.snapshot(orderId)).isPresent();
    }
}
