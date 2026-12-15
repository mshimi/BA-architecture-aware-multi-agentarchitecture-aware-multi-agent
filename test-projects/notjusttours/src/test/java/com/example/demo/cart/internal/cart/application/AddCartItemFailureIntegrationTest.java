package com.example.demo.cart.internal.cart.application;

import static org.assertj.core.api.Assertions.assertThat;

import com.example.demo.cart.internal.cart.domain.CartException;
import com.example.demo.cart.internal.shared.OwnerType;
import com.example.demo.catalog.internal.domain.excursion.ExcursionType;
import com.example.demo.catalog.internal.domain.excursion.transfer.TransferRequirement;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.transaction.annotation.Transactional;

/**
 * Group F of {@code docs/cart-pricing-test-scenarios.md} — every way pricing can fail surfaces as a
 * {@link CartException.NotPriceable} (the quote failure name, or the geography/transfer guard reason).
 */
class AddCartItemFailureIntegrationTest extends CartPricingFixtures {

    /** Seed a plain bookable SHARED excursion (schedule + adult rule + cancellation). */
    private UUID bookable(String title, TransferRequirement requirement) {
        UUID id = seedExcursion(title, ExcursionType.SHARED, requirement, null);
        openDailySchedule(id);
        adultRule(id, "50.00");
        attachCancellation(id);
        return id;
    }

    private static void assertNotPriceable(CartException failure, String reason) {
        assertThat(failure).isInstanceOf(CartException.NotPriceable.class);
        assertThat(failure).hasMessageContaining(reason);
    }

    @Test
    @Transactional
    void unknownSlugIsExcursionNotFound() {
        CartException failure = addExpectingFailure(command("no-such-excursion", null, 2, List.of()));
        assertNotPriceable(failure, "EXCURSION_NOT_FOUND");
    }

    @Test
    @Transactional
    void aDepartureWithinTheBookingLeadIsNotBookable() {
        bookable("F Within Lead", TransferRequirement.OPTIONAL);
        // Tomorrow is inside the schedule's default 7-day lead → produced but not released.
        var cmd = command(UUID.randomUUID(), OwnerType.GUEST, slug("F Within Lead"),
                LocalDate.now().plusDays(1), SLOT, null, 2, List.of());
        assertNotPriceable(addExpectingFailure(cmd), "NOT_BOOKABLE");
    }

    @Test
    @Transactional
    void aTimeSlotThatIsNotScheduledIsNotBookable() {
        bookable("F Bad Slot", TransferRequirement.OPTIONAL);
        // The daily schedule only opens 09:00; 15:00 is not a departure.
        var cmd = command(UUID.randomUUID(), OwnerType.GUEST, slug("F Bad Slot"),
                DEPARTURE, "15:00", null, 2, List.of());
        assertNotPriceable(addExpectingFailure(cmd), "NOT_BOOKABLE");
    }

    @Test
    @Transactional
    void aRequiredTransferWithoutAPickupIsNotBookable() {
        bookable("F Required No Pickup", TransferRequirement.REQUIRED);
        assertNotPriceable(addExpectingFailure(command(slug("F Required No Pickup"), null, 2, List.of())),
                "NOT_BOOKABLE");
    }

    @Test
    @Transactional
    void aPickupInAnUncoveredAreaIsRejected() {
        UUID id = bookable("F Uncovered Area", TransferRequirement.OPTIONAL);
        assignArea(id, UUID.randomUUID(), "10.00"); // the excursion covers some other area…
        Pickup pickup = seedAreaWithHotel("F Uncovered"); // …but the hotel is in a different one

        assertNotPriceable(addExpectingFailure(command(slug("F Uncovered Area"), pickup.hotelId(), 2, List.of())),
                "not available");
    }

    @Test
    @Transactional
    void anUnknownPickupPlaceIsRejected() {
        bookable("F Unknown Pickup", TransferRequirement.OPTIONAL);
        UUID ghostPlace = UUID.randomUUID(); // not a geography location
        assertNotPriceable(addExpectingFailure(command(slug("F Unknown Pickup"), ghostPlace, 2, List.of())),
                "unknown pickup place");
    }
}
