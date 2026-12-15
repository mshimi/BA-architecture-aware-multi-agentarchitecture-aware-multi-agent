package com.example.demo.cart.internal.cart.application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;

import com.example.demo.cart.internal.order.application.CheckoutCartUseCase;
import com.example.demo.cart.internal.order.domain.FrozenLineGross;
import com.example.demo.cart.internal.cart.domain.CartItem;
import com.example.demo.cart.internal.cart.domain.CartItemRepository;
import com.example.demo.cart.internal.cart.domain.ExcursionCartItem;
import com.example.demo.cart.internal.shared.OwnerType;
import com.example.demo.cart.internal.order.domain.Order;
import com.example.demo.cart.internal.order.domain.OrderException;
import com.example.demo.cart.internal.order.domain.OrderRepository;
import com.example.demo.cart.internal.order.domain.OrderStatus;
import com.example.demo.catalog.internal.domain.excursion.ExcursionType;
import com.example.demo.catalog.internal.domain.excursion.transfer.TransferRequirement;
import com.example.demo.payment.PaymentGateway;
import com.example.demo.shared.domain.money.Currency;
import java.math.BigDecimal;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.transaction.annotation.Transactional;

/**
 * The Cart → Order checkout logic end to end: opening an order over cart items, the whole-order validity, and
 * the single-holder supersede + extension budget. Extends the cart pricing fixture (same package) to seed a live
 * excursion and a customer cart item.
 */
class CheckoutFlowIntegrationTest extends CartPricingFixtures {

    @Autowired
    CheckoutCartUseCase checkout;

    @Autowired
    OrderRepository orders;

    @Autowired
    CartItemRepository cartItems;

    /**
     * The payment module's port, wrapped by the cart's {@code PaymentsGateway} ACL. Mocked so the supersede path's
     * session cancellation is observable — against the real Stripe gateway an unconfigured key makes the call fail
     * silently by design, which is indistinguishable from not calling it at all.
     */
    @MockitoBean
    PaymentGateway paymentGateway;

    private final UUID customer = UUID.randomUUID();

    private void seedLiveExcursionInCart(String title) {
        seedLiveExcursionInCart(title, false);
    }

    private void seedLiveExcursionInCart(String title, boolean onRequest) {
        UUID id = seedExcursion(title, ExcursionType.SHARED, TransferRequirement.OPTIONAL, null);
        openDailySchedule(id);
        adultRule(id, "50.00");
        attachCancellation(id);
        if (onRequest) {
            markOnRequest(id);
        }
        makeLive(id);
        ExcursionCartItem item = addAndLoadItem(
                command(customer, OwnerType.CUSTOMER, slug(title), DEPARTURE, SLOT, null, 1, List.of()));
        assertThat(item.id()).isNotNull();
        assertThat(item.onRequest()).isEqualTo(onRequest);
    }

    @Test
    @Transactional
    void checkoutOpensAnOrderOverTheWholeCart() {
        seedLiveExcursionInCart("Order One");

        CheckoutCartUseCase.CheckedOut result = checkout.execute(
                new CheckoutCartUseCase.Command(customer, List.of(), Currency.EUR));

        assertThat(result.orders()).hasSize(1);
        Order order = orders.findById(result.primary().orderId()).orElseThrow();
        assertThat(result.primary().reference()).startsWith("ORD-");
        assertThat(result.primary().confirmationRequired()).isFalse();
        assertThat(order.status()).isEqualTo(OrderStatus.CHECKOUT);
        assertThat(order.isValid(java.time.Instant.now())).isTrue();
        assertThat(order.items()).hasSize(1);
        assertThat(order.paymentCurrency()).isEqualTo(Currency.EUR);
    }

    @Test
    @Transactional
    void mixedCartSplitsIntoAnInstantAndARequestOrder() {
        // ON-REQUEST §5: one order can only be paid whole, so instant and on-request lines never share one.
        seedLiveExcursionInCart("Split Instant");
        seedLiveExcursionInCart("Split Request", true);

        CheckoutCartUseCase.CheckedOut result = checkout.execute(
                new CheckoutCartUseCase.Command(customer, List.of(), Currency.EUR));

        assertThat(result.orders()).hasSize(2);
        assertThat(result.primary().confirmationRequired()).isFalse(); // the instant order leads
        assertThat(result.orders().get(1).confirmationRequired()).isTrue();

        Order instant = orders.findById(result.primary().orderId()).orElseThrow();
        Order request = orders.findById(result.orders().get(1).orderId()).orElseThrow();
        assertThat(instant.confirmationRequired()).isFalse();
        assertThat(request.confirmationRequired()).isTrue();
        assertThat(instant.items()).hasSize(1);
        assertThat(request.items()).hasSize(1);
        assertThat(instant.items().get(0).id()).isNotEqualTo(request.items().get(0).id());
    }

    @Test
    @Transactional
    void anAllOnRequestCartOpensOneRequestOrder() {
        seedLiveExcursionInCart("Only Request", true);

        CheckoutCartUseCase.CheckedOut result = checkout.execute(
                new CheckoutCartUseCase.Command(customer, List.of(), Currency.EUR));

        assertThat(result.orders()).hasSize(1);
        assertThat(result.primary().confirmationRequired()).isTrue();
        assertThat(orders.findById(result.primary().orderId()).orElseThrow().status())
                .isEqualTo(OrderStatus.CHECKOUT);
    }

    @Test
    @Transactional
    void rejectsAnEmptyCart() {
        assertThatThrownBy(() -> checkout.execute(new CheckoutCartUseCase.Command(customer, List.of(), Currency.EUR)))
                .isInstanceOf(OrderException.NothingToCheckout.class);
    }

    @Test
    @Transactional
    void reCheckoutSupersedesTheOldOrder() {
        seedLiveExcursionInCart("Order Two");

        UUID first = checkout.execute(new CheckoutCartUseCase.Command(customer, List.of(), Currency.EUR))
                .primary().orderId();
        UUID second = checkout.execute(new CheckoutCartUseCase.Command(customer, List.of(), Currency.EUR))
                .primary().orderId();

        assertThat(orders.findById(first).orElseThrow().status()).isEqualTo(OrderStatus.SUPERSEDED);
        assertThat(orders.findById(second).orElseThrow().status()).isEqualTo(OrderStatus.CHECKOUT);
    }

    @Test
    @Transactional
    void supersedingAnOrderAwaitingPaymentCancelsItsLiveSession() {
        // A1: a displaced order whose Stripe session stays open can still be paid from the customer's old tab —
        // they get charged for items the new order also charges for, and the webhook lands on a SUPERSEDED order.
        seedLiveExcursionInCart("Order Session");
        UUID first = checkout.execute(new CheckoutCartUseCase.Command(customer, List.of(), Currency.EUR))
                .primary().orderId();

        Order awaiting = orders.findById(first).orElseThrow();
        awaiting.freezeForPayment(30, new BigDecimal("50.00"), "cs_live_1",
                new FrozenLineGross(Map.of(awaiting.items().getFirst().id(), new BigDecimal("50.00"))), java.time.Instant.now());
        orders.save(awaiting);

        checkout.execute(new CheckoutCartUseCase.Command(customer, List.of(), Currency.EUR));

        verify(paymentGateway).cancelSession("cs_live_1");
        assertThat(orders.findById(first).orElseThrow().status()).isEqualTo(OrderStatus.SUPERSEDED);
    }

    @Test
    @Transactional
    void supersedingAnOrderThatNeverReachedPaymentTouchesNoSession() {
        seedLiveExcursionInCart("Order No Session");
        checkout.execute(new CheckoutCartUseCase.Command(customer, List.of(), Currency.EUR));

        checkout.execute(new CheckoutCartUseCase.Command(customer, List.of(), Currency.EUR));

        verifyNoInteractions(paymentGateway); // still CHECKOUT — there is no session to cancel
    }

    @Test
    @Transactional
    void theLockingCartReadSeesExactlyWhatTheOrdinaryOneSees() {
        // A2: checkout reads the owner's items FOR UPDATE so concurrent submits serialize. Postgres enforces the
        // serialization itself — what a test can pin is that the two queries stayed in step, since they are separate
        // copies of the same native SQL and an edit to one but not the other would silently change what checkout
        // operates on. (That the locked SQL is valid is exercised by every other test here: execute() now uses it.)
        seedLiveExcursionInCart("Order Locked");

        List<UUID> plain = cartItems.findAllActiveByOwner(customer, OwnerType.CUSTOMER)
                .stream().map(CartItem::id).sorted().toList();
        List<UUID> locked = cartItems.findAllActiveByOwnerForUpdate(customer, OwnerType.CUSTOMER)
                .stream().map(CartItem::id).sorted().toList();

        assertThat(locked).isNotEmpty().isEqualTo(plain);
    }

    @Test
    @Transactional
    void enforcesTheExtensionBudget() {
        seedLiveExcursionInCart("Order Budget");

        // 1st creates (reset→0); the next 3 supersede-and-retry bump to 3; the 5th is rejected.
        for (int i = 0; i < 4; i++) {
            checkout.execute(new CheckoutCartUseCase.Command(customer, List.of(), Currency.EUR));
        }
        assertThatThrownBy(() -> checkout.execute(new CheckoutCartUseCase.Command(customer, List.of(), Currency.EUR)))
                .isInstanceOf(OrderException.ExtensionLimitReached.class);
    }
}
