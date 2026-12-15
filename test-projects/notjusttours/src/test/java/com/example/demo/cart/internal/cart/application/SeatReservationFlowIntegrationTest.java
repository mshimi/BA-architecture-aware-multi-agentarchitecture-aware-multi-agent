package com.example.demo.cart.internal.cart.application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;

import com.example.demo.cart.internal.cart.domain.CartItemRepository;
import com.example.demo.cart.internal.cart.domain.ExcursionCartItem;
import com.example.demo.cart.internal.order.application.CheckoutCartUseCase;
import com.example.demo.cart.internal.order.application.InitiatePaymentUseCase;
import com.example.demo.cart.internal.order.domain.OrderException;
import com.example.demo.cart.internal.shared.OwnerType;
import com.example.demo.catalog.BookingPricing;
import com.example.demo.catalog.internal.domain.excursion.ExcursionType;
import com.example.demo.catalog.internal.domain.excursion.transfer.TransferRequirement;
import com.example.demo.excursionseats.internal.domain.SeatReservationRepository;
import com.example.demo.payment.PaymentGateway;
import com.example.demo.shared.domain.Result;
import com.example.demo.shared.domain.money.Currency;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.transaction.annotation.Transactional;

/**
 * The hard seat hold end to end (docs/features/seat-reservation.md): payment initiation claims the party's
 * seats inside the pricing transaction, the claim shrinks what the catalog still advertises, a competitor's
 * initiation for more than the remainder fails as {@code ItemsNotBookable} — and a retried initiation of the
 * same order never counts its own previous claim against itself.
 */
class SeatReservationFlowIntegrationTest extends CartPricingFixtures {

    @Autowired
    CheckoutCartUseCase checkout;

    @Autowired
    InitiatePaymentUseCase initiate;

    @Autowired
    CartItemRepository cartItems;

    @Autowired
    SeatReservationRepository reservations;

    @Autowired
    BookingPricing pricing;

    @MockitoBean
    PaymentGateway paymentGateway;

    /** Check out {@code adults} seats of the excursion for a fresh customer; returns the order id. */
    private UUID orderFor(UUID customer, String title, int adults) {
        ExcursionCartItem item = addAndLoadItem(
                command(customer, OwnerType.CUSTOMER, slug(title), DEPARTURE, SLOT, null, adults, List.of()));
        return checkout.execute(new CheckoutCartUseCase.Command(customer, List.of(item.id()), Currency.EUR))
                .primary().orderId();
    }

    private void stubStripe() {
        when(paymentGateway.createCheckoutSession(any())).thenReturn(
                Result.success(new PaymentGateway.CheckoutSession("cs_test_" + UUID.randomUUID(), "secret")));
    }

    private UUID seedTwentySeatExcursion(String title) {
        UUID id = seedExcursion(title, ExcursionType.SHARED, TransferRequirement.OPTIONAL, null);
        openDailySchedule(id); // 20 seats, one slot
        adultRule(id, "50.00");
        attachCancellation(id);
        makeLive(id);
        return id;
    }

    @Test
    @Transactional
    void initiationReservesThePartyAndTheCatalogStopsAdvertisingThoseSeats() {
        seedTwentySeatExcursion("Hold Mine");
        stubStripe();
        UUID customer = UUID.randomUUID();
        UUID orderId = orderFor(customer, "Hold Mine", 3);

        assertThat(pricing.remainingSeats(slug("Hold Mine"), DEPARTURE, SLOT)).isEqualTo(20);

        initiate.execute(orderId, customer, "payer@example.com");
        em.flush();

        assertThat(reservations.findByOrderId(orderId))
                .singleElement()
                .satisfies(claim -> {
                    assertThat(claim.seats()).isEqualTo(3);
                    assertThat(claim.departureDate()).isEqualTo(DEPARTURE);
                    assertThat(claim.timeSlot()).isEqualTo(SLOT);
                });
        // The claim counts as held everywhere the ledger is read — 17 is what anyone else can still buy.
        assertThat(pricing.remainingSeats(slug("Hold Mine"), DEPARTURE, SLOT)).isEqualTo(17);
    }

    @Test
    @Transactional
    void aCompetitorCannotInitiateForMoreThanWhatRemains() {
        seedTwentySeatExcursion("Hold Race");
        stubStripe();
        UUID first = UUID.randomUUID();
        UUID second = UUID.randomUUID();
        UUID firstOrder = orderFor(first, "Hold Race", 18);
        UUID secondOrder = orderFor(second, "Hold Race", 3); // quoted fine when 20 were free

        initiate.execute(firstOrder, first, "first@example.com");
        em.flush();

        // 2 seats remain; the competitor's 3-seat initiation must fail the hard re-check — and BEFORE any
        // session is opened or promo/credit side effect runs.
        assertThatThrownBy(() -> initiate.execute(secondOrder, second, "second@example.com"))
                .isInstanceOf(OrderException.ItemsNotBookable.class);
        assertThat(reservations.findByOrderId(secondOrder)).isEmpty();
    }

    @Test
    @Transactional
    void aRetriedInitiationDoesNotCountItsOwnClaimAgainstItself() {
        seedTwentySeatExcursion("Hold Retry");
        UUID customer = UUID.randomUUID();
        UUID orderId = orderFor(customer, "Hold Retry", 15); // more than half the boat — a self-block would show

        // Attempt 1: the pricing transaction commits (claim included) but Stripe says no — the order stays
        // CHECKOUT with its reservation standing, exactly the shape a customer's retry then meets.
        when(paymentGateway.createCheckoutSession(any()))
                .thenReturn(Result.failure(PaymentGateway.Failure.GATEWAY_ERROR))
                .thenReturn(Result.success(new PaymentGateway.CheckoutSession("cs_test_retry", "secret")));
        assertThatThrownBy(() -> initiate.execute(orderId, customer, "payer@example.com"))
                .isInstanceOf(OrderException.NotReadyForPayment.class);
        em.flush();
        assertThat(reservations.findByOrderId(orderId)).hasSize(1);

        // Attempt 2 succeeds: 15 of 20 free would be a self-block if the order counted its own claim.
        initiate.execute(orderId, customer, "payer@example.com");
        em.flush();

        // Still exactly ONE claim for the order — released and re-taken, never stacked.
        assertThat(reservations.findByOrderId(orderId)).hasSize(1);
        assertThat(pricing.remainingSeats(slug("Hold Retry"), DEPARTURE, SLOT)).isEqualTo(5);
    }

    @Test
    @Transactional
    void twoLinesOnTheSameDepartureAreCheckedAsOneSum() {
        seedTwentySeatExcursion("Hold Sum");
        stubStripe();
        UUID blocker = UUID.randomUUID();
        initiate.execute(orderFor(blocker, "Hold Sum", 17), blocker, "blocker@example.com");
        em.flush();

        // A 3-seat and a 2-seat line of ONE order against 3 remaining: each fits alone, the pair must not.
        // (Different party sizes — identical lines would merge at add-to-cart as duplicates.)
        UUID customer = UUID.randomUUID();
        ExcursionCartItem lineA = addAndLoadItem(
                command(customer, OwnerType.CUSTOMER, slug("Hold Sum"), DEPARTURE, SLOT, null, 3, List.of()));
        ExcursionCartItem lineB = addAndLoadItem(
                command(customer, OwnerType.CUSTOMER, slug("Hold Sum"), DEPARTURE, SLOT, null, 2, List.of()));
        UUID orderId = checkout.execute(new CheckoutCartUseCase.Command(customer,
                List.of(lineA.id(), lineB.id()), Currency.EUR)).primary().orderId();

        assertThatThrownBy(() -> initiate.execute(orderId, customer, "pair@example.com"))
                .isInstanceOf(OrderException.ItemsNotBookable.class);
    }
}
