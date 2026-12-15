package com.example.demo.cart.internal.cart.application;

import static org.assertj.core.api.Assertions.assertThat;

import com.example.demo.cart.internal.cart.domain.CartException;
import com.example.demo.cart.internal.cart.domain.ExcursionCartItem;
import com.example.demo.cart.internal.shared.OwnerType;
import com.example.demo.catalog.internal.domain.excursion.ExcursionType;
import com.example.demo.catalog.internal.domain.excursion.transfer.TransferRequirement;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.transaction.annotation.Transactional;

/**
 * Group G of {@code docs/cart-pricing-test-scenarios.md} — the cart-rule guards that run once an item is priced:
 * an identical selection is rejected as a duplicate, a different selection is accepted, and each owner has its own
 * cart. (The count/value limits need a configurable {@code CartConfig}, which has no public factory yet.)
 */
class AddCartItemCartRulesIntegrationTest extends CartPricingFixtures {

    /** Seed a plain bookable SHARED excursion and return its slug. */
    private String bookable(String title) {
        UUID id = seedExcursion(title, ExcursionType.SHARED, TransferRequirement.OPTIONAL, null);
        openDailySchedule(id);
        adultRule(id, "50.00");
        attachCancellation(id);
        return slug(title);
    }

    @Test
    @Transactional
    void addingTheSameSelectionTwiceIsADuplicate() {
        String slug = bookable("G Duplicate");
        UUID user = UUID.randomUUID();
        var cmd = command(user, OwnerType.GUEST, slug, DEPARTURE, SLOT, null, 2, List.of());

        addAndLoadItem(cmd);
        CartException failure = addExpectingFailure(cmd); // same owner, same selection

        assertThat(failure).isInstanceOf(CartException.DuplicateItem.class);
    }

    @Test
    @Transactional
    void theSameExcursionOnADifferentDateIsASecondItem() {
        String slug = bookable("G Different Date");
        UUID user = UUID.randomUUID();

        addAndLoadItem(command(user, OwnerType.GUEST, slug, DEPARTURE, SLOT, null, 2, List.of()));
        ExcursionCartItem second = addAndLoadItem(
                command(user, OwnerType.GUEST, slug, DEPARTURE.plusDays(1), SLOT, null, 2, List.of()));

        assertThat(second).isNotNull(); // a different departure is not a duplicate → both added
    }

    @Test
    @Transactional
    void guestAndCustomerHaveSeparateCarts() {
        String slug = bookable("G Separate Carts");

        // The very same selection under two owners is not a cross-owner duplicate — each has its own cart.
        addAndLoadItem(command(UUID.randomUUID(), OwnerType.GUEST, slug, DEPARTURE, SLOT, null, 2, List.of()));
        ExcursionCartItem asCustomer = addAndLoadItem(
                command(UUID.randomUUID(), OwnerType.CUSTOMER, slug, DEPARTURE, SLOT, null, 2, List.of()));

        assertThat(asCustomer).isNotNull();
    }
}
