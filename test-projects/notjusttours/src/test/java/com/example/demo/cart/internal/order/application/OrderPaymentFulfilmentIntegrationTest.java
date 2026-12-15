package com.example.demo.cart.internal.order.application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;

import com.example.demo.fulfilment.internal.domain.agreement.BookingRepository;
import com.example.demo.cart.internal.cart.domain.TransferCartItem;
import com.example.demo.cart.internal.order.domain.FrozenLineGross;
import com.example.demo.cart.internal.order.domain.Order;
import com.example.demo.cart.internal.order.domain.OrderItem;
import com.example.demo.cart.internal.order.domain.OrderRepository;
import com.example.demo.cart.internal.order.domain.OrderStatus;
import com.example.demo.cart.internal.shared.OwnerType;
import com.example.demo.cart.internal.shared.References;
import com.example.demo.cart.OrderEvent;
import com.example.demo.cart.PaidOrder;
import com.example.demo.cart.PaidOrders;
import com.example.demo.cart.Party;
import com.example.demo.cart.TransferBreakdown;
import com.example.demo.cart.TransferWay;
import com.example.demo.payment.PaymentEvent;
import com.example.demo.shared.domain.money.Currency;
import com.example.demo.shared.domain.money.Money;
import jakarta.persistence.EntityManager;
import java.math.BigDecimal;
import java.time.Duration;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * The full asynchronous payment → fulfilment chain across the two module hops: {@code PaymentEvent.Succeeded} →
 * (cart) {@code OrderPaymentListener} marks the order PAID + stores the fee, raising {@code OrderEvent.Paid} →
 * (fulfilment) {@code OrderPaidListener} pulls the {@code PaidOrder} snapshot through the gateway and mints the
 * booking. Deliberately NOT {@code @Transactional} — {@code @ApplicationModuleListener} fires after commit, which
 * never happens inside a rollback-only test transaction; state is committed for real and cleaned up afterwards.
 */
@SpringBootTest
class OrderPaymentFulfilmentIntegrationTest {

    @Autowired
    OrderRepository orders;

    @Autowired
    BookingRepository bookings;

    @Autowired
    PaidOrders paidOrders;

    @Autowired
    ApplicationEventPublisher events;

    @Autowired
    TransactionTemplate tx;

    @Autowired
    EntityManager em;

    private UUID orderId;

    /**
     * Undo everything, and keep trying until it works.
     *
     * <p>The fulfilment hop is asynchronous and not every test here waits for it — the settlement test asserts
     * on the snapshot and is finished long before the booking is minted. So a listener can still be writing
     * the booking, its rides and its money history while this runs, which is exactly what used to happen: the
     * child rows were deleted, the listener then inserted more of them, and the booking delete failed on a
     * foreign key. Intermittently, which is the worst way for a suite to fail.
     *
     * <p>Retrying is the honest fix rather than sleeping. Every statement here is idempotent, so the loop
     * simply outlives whatever is still in flight — and a delete that never succeeds still fails the build
     * after twenty seconds instead of hanging.
     */
    @AfterEach
    void cleanUp() {
        if (orderId == null) {
            return;
        }
        await().atMost(Duration.ofSeconds(20)).ignoreExceptions()
                .untilAsserted(() -> tx.executeWithoutResult(status -> deleteOrderAndItsBookings()));
    }

    private void deleteOrderAndItsBookings() {
        // Reached through fulfilment_bookings.order_id, which V34 added. This used to find the bookings
        // through their rides, that being the only order link there was, and so would have missed an
        // excursion booking entirely.
        for (String child : List.of("fulfilment_booking_sales_history", "fulfilment_booking_cost_history",
                "fulfilment_booking_payments")) {
            em.createNativeQuery("delete from " + child + " where booking_id in "
                    + "(select id from fulfilment_bookings where order_id = :id)")
                    .setParameter("id", orderId)
                    .executeUpdate();
        }
        em.createNativeQuery("delete from fulfilment_rides where order_id = :id")
                .setParameter("id", orderId)
                .executeUpdate();
        em.createNativeQuery("delete from fulfilment_bookings where order_id = :id")
                .setParameter("id", orderId)
                .executeUpdate();
        // The join rows must go before the cart items they reference (FK order_items → cart_items).
        em.createNativeQuery("with items as (delete from order_items where order_id = :id "
                + "returning order_item_id) delete from cart_items where id in (select order_item_id from items)")
                .setParameter("id", orderId)
                .executeUpdate();
        em.createNativeQuery("delete from orders where id = :id").setParameter("id", orderId).executeUpdate();
        // The late-payment case raises an admin notification. This test commits for real (after-commit
        // listeners need it), and AdminNotificationIntegrationTest counts *all* rows, so leaving it behind
        // fails an unrelated test.
        em.createNativeQuery("delete from admin_notifications where payload ->> 'orderId' = :id")
                .setParameter("id", orderId.toString())
                .executeUpdate();
    }

    /** Admin notifications raised for {@link #orderId} — the ops alert's delivery, counted straight from the table. */
    private long adminAlertsForOrder() {
        return tx.execute(status -> ((Number) em
                .createNativeQuery("select count(*) from admin_notifications where payload ->> 'orderId' = :id")
                .setParameter("id", orderId.toString())
                .getSingleResult()).longValue());
    }

    @Test
    void aRedeliveredPaidEventDoesNotMintASecondSetOfBookings() {
        // booking A7: the fulfilment listener's existsByOrderId guard is check-then-act, and it runs async in its
        // own transaction. Two deliveries of the same OrderEvent.Paid could both pass it and each mint a full set of
        // bookings with fresh BKG- references — which finance then double-posts, since its idempotency keys off the
        // reference. The listener now takes an advisory lock on the order before checking.
        Order seeded = seedFrozenOrder("cs_redelivery_test");
        orderId = seeded.id();

        // Drive the fulfilment listener directly, twice. Going through two PaymentEvent.Succeeded instead would
        // prove nothing here: the order's @Version makes the second cart-side listener lose and never raise a
        // second Paid, so OrderPaidListener would only ever run once.
        tx.executeWithoutResult(status -> {
            Order order = orders.findById(orderId).orElseThrow();
            order.markPaid(Money.of(new BigDecimal("3.50"), Currency.EUR), java.time.Instant.now());
            orders.save(order);
        });
        tx.executeWithoutResult(status -> {
            events.publishEvent(new OrderEvent.Paid(orderId));
            events.publishEvent(new OrderEvent.Paid(orderId)); // the redelivery
        });

        await().atMost(Duration.ofSeconds(20))
                .untilAsserted(() -> assertThat(bookings.existsByOrderId(orderId)).isTrue());
        // Give any second fulfilment attempt time to land before counting, so this can actually fail.
        await().during(Duration.ofSeconds(2)).atMost(Duration.ofSeconds(20))
                .untilAsserted(() -> assertThat(bookingsForOrder()).isEqualTo(1)); // one line, one booking
    }

    /**
     * Bookings minted for {@link #orderId}, counted straight from the tables (the repository has no
     * count-by-order). The order link lives on the rides, so distinct bookings are counted through them.
     */
    private long bookingsForOrder() {
        return tx.execute(status -> ((Number) em
                .createNativeQuery("select count(distinct booking_id) from fulfilment_rides where order_id = :id")
                .setParameter("id", orderId)
                .getSingleResult()).longValue());
    }

    @Test
    void theSettlementUsesTheGrossFrozenAtPaymentTimeNotAFreshConversion() {
        // D5: the snapshot the fulfilment module pulls used to re-convert every line at fulfilment-time rates. Here the
        // frozen per-line gross (100.00) deliberately differs from what converting the item's own breakdown would
        // give (120.00, since the breakdown is already in the payment currency and conversion is the identity). If
        // the settlement re-converted, sales would come back as 120.00.
        Order seeded = tx.execute(status -> {
            Order order = newTransferOrder();
            order.freezeForPayment(60, new BigDecimal("100.00"), "cs_frozen_fx_test",
                    new FrozenLineGross(Map.of(order.items().getFirst().id(), new BigDecimal("100.00"))), java.time.Instant.now());
            return orders.save(order);
        });
        orderId = seeded.id();

        tx.executeWithoutResult(status -> events.publishEvent(new PaymentEvent.Succeeded(
                orderId, "cs_frozen_fx_test", Money.of(new BigDecimal("3.50"), Currency.EUR))));
        await().atMost(Duration.ofSeconds(15)).untilAsserted(() ->
                assertThat(orders.findById(orderId).orElseThrow().status()).isEqualTo(OrderStatus.PAID));

        PaidOrder snapshot = paidOrders.snapshot(orderId).orElseThrow();

        assertThat(snapshot.items()).singleElement().satisfies(line -> {
            assertThat(line.sales()).isEqualTo(Money.of(new BigDecimal("100.00"), Currency.EUR));
            assertThat(line.netSales()).isEqualTo(Money.of(new BigDecimal("96.50"), Currency.EUR)); // 100.00 − 3.50
        });
    }

    /** An unfrozen CHECKOUT order over one transfer item whose breakdown grand total is 120.00 EUR. */
    private Order newTransferOrder() {
        return newTransferOrder("Africa/Cairo");
    }

    /** The same order, on {@code zoneId} — so a test can prove the zone TRAVELS rather than matching by luck. */
    private Order newTransferOrder(String zoneId) {
        TransferWay outbound = new TransferWay(TransferBreakdown.Leg.OUTBOUND, UUID.randomUUID(),
                UUID.randomUUID(), null, null, LocalDate.now().plusDays(7), LocalTime.of(9, 30),
                new TransferWay.Vehicle("Toyota", "Hiace", "VAN", 7, null,
                        new TransferWay.Features(true, false, false, false)),
                "Hurghada Airport", "El Gouna", null, 90, 24, zoneId);
        TransferCartItem item = TransferCartItem.create(UUID.randomUUID(), OwnerType.CUSTOMER,
                UUID.randomUUID(), Party.of(2, List.of()), 60, List.of(outbound),
                List.of(new TransferBreakdown.WayNet(TransferBreakdown.Leg.OUTBOUND,
                        Money.of(new BigDecimal("120.00"), Currency.EUR), BigDecimal.ZERO)), null, java.time.Instant.now());
        return Order.create(References.order(), UUID.randomUUID(), Currency.EUR, 60, List.<OrderItem>of(item), java.time.Instant.now());
    }

    /** A frozen (AWAITING_PAYMENT) order over one transfer item, committed for real. */
    private Order seedFrozenOrder(String sessionRef) {
        return tx.execute(status -> {
            Order order = newTransferOrder();
            order.freezeForPayment(60, new BigDecimal("120.00"), sessionRef,
                    new FrozenLineGross(Map.of(order.items().getFirst().id(), new BigDecimal("120.00"))), java.time.Instant.now());
            return orders.save(order);
        });
    }

    @Test
    void aSucceededPaymentEventuallyMintsTheBookings() {
        Money fee = Money.of(new BigDecimal("3.50"), Currency.EUR);

        Order seeded = seedFrozenOrder("cs_fulfilment_test");
        orderId = seeded.id();

        // The webhook's event, published in its own committed transaction (after-commit listeners need it).
        tx.executeWithoutResult(status ->
                events.publishEvent(new PaymentEvent.Succeeded(orderId, "cs_fulfilment_test", fee)));

        // Hop 1: the cart side marks the order PAID and stores the fee.
        await().atMost(Duration.ofSeconds(15)).untilAsserted(() -> {
            Order paid = orders.findById(orderId).orElseThrow();
            assertThat(paid.status()).isEqualTo(OrderStatus.PAID);
            assertThat(paid.processorFee()).isEqualTo(fee);
        });

        // Hop 2: the fulfilment side pulls the snapshot and mints the booking.
        await().atMost(Duration.ofSeconds(15))
                .untilAsserted(() -> assertThat(bookings.existsByOrderId(orderId)).isTrue());
    }

    /**
     * The zone the transfer was sold on reaches the ride that fulfils it.
     *
     * <p>Deliberately <strong>not</strong> Africa/Cairo. Every fallback in this chain — the cart item's, the
     * booked schedule's, the ride's — answers with the business zone when it has nothing, so a Cairo fixture
     * would pass whether the value travelled or was silently dropped and defaulted. Reykjavik can only be there
     * if it was carried the whole way: transfers quote → cart leg → paid order → minted ride.
     */
    @Test
    void theRideIsMintedOnTheZoneTheTransferWasSoldOn() {
        Order seeded = tx.execute(status -> {
            Order order = newTransferOrder("Atlantic/Reykjavik");
            order.freezeForPayment(60, new BigDecimal("120.00"), "cs_zone_test",
                    new FrozenLineGross(Map.of(order.items().getFirst().id(), new BigDecimal("120.00"))),
                    java.time.Instant.now());
            return orders.save(order);
        });
        orderId = seeded.id();

        tx.executeWithoutResult(status -> {
            Order order = orders.findById(orderId).orElseThrow();
            order.markPaid(Money.of(new BigDecimal("3.50"), Currency.EUR), java.time.Instant.now());
            orders.save(order);
        });
        tx.executeWithoutResult(status -> events.publishEvent(new OrderEvent.Paid(orderId)));

        await().atMost(Duration.ofSeconds(20)).untilAsserted(() -> {
            assertThat(bookings.existsByOrderId(orderId)).isTrue();
            @SuppressWarnings("unchecked")
            List<String> zones = em.createNativeQuery(
                            "select r.zone_id from fulfilment_rides r where r.order_id = :orderId")
                    .setParameter("orderId", orderId)
                    .getResultList();
            assertThat(zones).isNotEmpty().allMatch("Atlantic/Reykjavik"::equals);
        });
    }

    @Test
    void aLatePaymentIsRefusedPermanentlyAndDropsOutOfTheReconciliationWorkList() {
        // A3: the listener refuses a payment that lands after the window and tells ops to refund. Before the refusal
        // was persisted, findStranded() still offered the order to reconciliation, which honoured it (Stripe keeps
        // reporting the session as paid — refunding does not un-complete a checkout session) and minted the bookings
        // on the next restart. The customer kept the refund AND the bookings.
        Order seeded = seedFrozenOrder("cs_late_test");
        orderId = seeded.id();
        tx.executeWithoutResult(status -> {
            Order order = orders.findById(orderId).orElseThrow();
            order.expire(); // the window closed before the customer paid
            orders.save(order);
        });

        tx.executeWithoutResult(status -> events.publishEvent(
                new PaymentEvent.Succeeded(orderId, "cs_late_test", Money.of(new BigDecimal("3.50"), Currency.EUR))));

        await().atMost(Duration.ofSeconds(15)).untilAsserted(() ->
                assertThat(orders.findById(orderId).orElseThrow().latePaymentRefusedAt()).isNotNull());
        // ...and someone is told: the refusal is only actionable if it reaches an admin.
        await().atMost(Duration.ofSeconds(15)).untilAsserted(() -> assertThat(adminAlertsForOrder()).isEqualTo(1));

        Order refused = orders.findById(orderId).orElseThrow();
        assertThat(refused.status()).isEqualTo(OrderStatus.EXPIRED); // never fulfilled
        assertThat(orders.findStranded()).extracting(Order::id).doesNotContain(orderId);
        assertThat(bookings.existsByOrderId(orderId)).isFalse();
    }
}
