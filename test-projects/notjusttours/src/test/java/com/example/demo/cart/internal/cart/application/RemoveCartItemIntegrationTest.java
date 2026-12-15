package com.example.demo.cart.internal.cart.application;

import static org.assertj.core.api.Assertions.assertThat;

import com.example.demo.cart.internal.cart.domain.CartException;
import com.example.demo.cart.internal.cart.domain.CartItem;
import com.example.demo.cart.internal.order.application.CheckoutCartUseCase;
import com.example.demo.cart.internal.order.domain.OrderRepository;
import com.example.demo.cart.internal.order.domain.OrderStatus;
import com.example.demo.cart.internal.shared.OwnerType;
import com.example.demo.catalog.internal.domain.excursion.ExcursionType;
import com.example.demo.catalog.internal.domain.excursion.transfer.TransferRequirement;
import com.example.demo.shared.domain.money.Currency;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.transaction.annotation.Transactional;

/**
 * Removing a cart item ({@link RemoveCartItemUseCase}): the soft delete takes the item out of the owner's cart, is
 * scoped to the owner, and — through the {@code CartEvent.ItemRemoved} listener — invalidates any active order still
 * holding the item (the shared-row order model). Extends the cart pricing fixture (same package) to seed a live
 * excursion and add it to a cart.
 */
class RemoveCartItemIntegrationTest extends CartPricingFixtures {

    @Autowired
    RemoveCartItemUseCase removeCartItem;

    @Autowired
    GetCartUseCase getCart;

    @Autowired
    CheckoutCartUseCase checkout;

    @Autowired
    OrderRepository orders;

    /** Seed a bookable, live SHARED excursion and return its slug. */
    private String seedBookable(String title) {
        UUID id = seedExcursion(title, ExcursionType.SHARED, TransferRequirement.OPTIONAL, null);
        openDailySchedule(id);
        adultRule(id, "50.00");
        attachCancellation(id);
        makeLive(id);
        return slug(title);
    }

    @Test
    @Transactional
    void removingAnItemTakesItOutOfTheOwnersCart() {
        String slug = seedBookable("Remove Me");
        UUID user = UUID.randomUUID();
        UUID itemId = addAndLoadItem(command(user, OwnerType.GUEST, slug, DEPARTURE, SLOT, null, 2, List.of())).id();
        assertThat(getCart.execute(user, OwnerType.GUEST).items()).extracting(CartItem::id).containsExactly(itemId);

        var result = removeCartItem.execute(new RemoveCartItemUseCase.Command(user, OwnerType.GUEST, itemId));

        assertThat(result.isSuccess()).isTrue();
        em.flush();
        em.clear(); // the removed item must be gone from a fresh read (soft-deleted → no longer ACTIVE)
        assertThat(getCart.execute(user, OwnerType.GUEST).items()).isEmpty();
    }

    @Test
    @Transactional
    void removingAnUnknownItemFailsWithItemNotFound() {
        UUID user = UUID.randomUUID();

        var result = removeCartItem.execute(new RemoveCartItemUseCase.Command(user, OwnerType.GUEST, UUID.randomUUID()));

        assertThat(result.isFailure()).isTrue();
        CartException failure = result.fold(ok -> null, f -> f);
        assertThat(failure).isInstanceOf(CartException.ItemNotFound.class);
    }

    @Test
    @Transactional
    void anItemIsNotRemovableByAnotherOwner() {
        String slug = seedBookable("Owner Scoped");
        UUID owner = UUID.randomUUID();
        UUID itemId = addAndLoadItem(command(owner, OwnerType.GUEST, slug, DEPARTURE, SLOT, null, 1, List.of())).id();

        var result = removeCartItem.execute(new RemoveCartItemUseCase.Command(UUID.randomUUID(), OwnerType.GUEST, itemId));

        assertThat(result.isFailure()).isTrue(); // not in the other owner's cart
        em.flush();
        em.clear();
        // still in the real owner's cart — the foreign remove did nothing
        assertThat(getCart.execute(owner, OwnerType.GUEST).items()).extracting(CartItem::id).containsExactly(itemId);
    }

    @Test
    @Transactional
    void removingAHeldItemInvalidatesTheOrderHoldingIt() {
        String slug = seedBookable("Held Item");
        UUID customer = UUID.randomUUID();
        UUID itemId = addAndLoadItem(command(customer, OwnerType.CUSTOMER, slug, DEPARTURE, SLOT, null, 1, List.of())).id();
        UUID orderId = checkout.execute(new CheckoutCartUseCase.Command(customer, List.of(itemId), Currency.EUR)).primary().orderId();
        assertThat(orders.findById(orderId).orElseThrow().status()).isEqualTo(OrderStatus.CHECKOUT);

        var result = removeCartItem.execute(new RemoveCartItemUseCase.Command(customer, OwnerType.CUSTOMER, itemId));

        assertThat(result.isSuccess()).isTrue();
        // The order listener runs AFTER_COMMIT since A13 (a Stripe hiccup must never delay the customer's
        // removal), so the removal has to actually commit before the displaced order can be observed.
        org.springframework.test.context.transaction.TestTransaction.flagForCommit();
        org.springframework.test.context.transaction.TestTransaction.end();

        try {
            // the order that held the now-removed item is displaced
            assertThat(orders.findById(orderId).orElseThrow().status()).isEqualTo(OrderStatus.EXPIRED);
            assertThat(getCart.execute(customer, OwnerType.CUSTOMER).items()).isEmpty();
        } finally {
            // The commit above was real, and this suite's contract is a clean database (every other test
            // rolls back) — a lingering live excursion here broke catalog's absolute-count assertions.
            // Scrub exactly what was committed, in a second committed transaction.
            org.springframework.test.context.transaction.TestTransaction.start();
            java.util.UUID excursionId = queries.bySlug(slug).orElseThrow().id();
            em.createNativeQuery("delete from order_items where order_id = :id")
                    .setParameter("id", orderId).executeUpdate();
            em.createNativeQuery("delete from orders where id = :id")
                    .setParameter("id", orderId).executeUpdate();
            em.createNativeQuery("delete from cart_items where id = :id")
                    .setParameter("id", itemId).executeUpdate();
            em.createNativeQuery("delete from live_excursions where excursion_id = :id")
                    .setParameter("id", excursionId).executeUpdate();
            var seeded = em.find(com.example.demo.catalog.internal.domain.excursion.Excursion.class, excursionId);
            if (seeded != null) {
                em.remove(seeded);
            }
            org.springframework.test.context.transaction.TestTransaction.flagForCommit();
            org.springframework.test.context.transaction.TestTransaction.end();
        }
    }
}
