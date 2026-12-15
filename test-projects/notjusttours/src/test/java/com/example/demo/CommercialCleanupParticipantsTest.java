package com.example.demo;

import static org.assertj.core.api.Assertions.assertThat;

import com.example.demo.cart.internal.shared.CartCleanupParticipant;
import com.example.demo.fulfilment.internal.infrastructure.FulfilmentCleanupParticipant;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.annotation.Transactional;

@SpringBootTest
@Transactional
class CommercialCleanupParticipantsTest {

    @Autowired CartCleanupParticipant cart;
    @Autowired FulfilmentCleanupParticipant fulfilment;
    @Autowired JdbcTemplate jdbc;

    @ParameterizedTest
    @ValueSource(strings = {"ACTIVE", "EXPIRED"})
    void protectsCartHistoryInEveryState(String status) {
        UUID owner = UUID.randomUUID();
        seedCart(owner, status);
        assertThat(cart.blockingReasons(Set.of(owner)))
                .isEqualTo(Map.of(owner, Set.of("CART_HISTORY")));
    }

    @ParameterizedTest
    @ValueSource(strings = {
            "CHECKOUT", "CONFIRMATION_REQUESTED", "CONFIRMED", "AWAITING_PAYMENT",
            "PAID", "DECLINED", "CANCELLED", "PAYMENT_FAILED", "EXPIRED", "SUPERSEDED"
    })
    void protectsOrderHistoryInEveryState(String status) {
        UUID owner = UUID.randomUUID();
        seedOrder(owner, status);
        assertThat(cart.blockingReasons(Set.of(owner)))
                .isEqualTo(Map.of(owner, Set.of("ORDER_HISTORY")));
    }

    @ParameterizedTest
    @CsvSource({
            "OPEN,LIVE", "CLOSED,LIVE", "BLOCKED,LIVE",
            "OPEN,CANCELLED", "CLOSED,CANCELLED", "BLOCKED,CANCELLED"
    })
    void protectsBookingsWithoutAnOrder(String status, String agreement) {
        UUID owner = UUID.randomUUID();
        seedBooking(owner, status, agreement);
        assertThat(fulfilment.blockingReasons(Set.of(owner)))
                .isEqualTo(Map.of(owner, Set.of("BOOKING_HISTORY")));
    }

    @Test
    void returnsEveryRequestedAccountAndPreservesProtectedRecords() {
        UUID protectedOwner = UUID.randomUUID();
        UUID emptyOwner = UUID.randomUUID();
        UUID unrelatedOwner = UUID.randomUUID();
        seedCart(protectedOwner, "EXPIRED");
        seedOrder(protectedOwner, "CANCELLED");
        seedBooking(protectedOwner, "CLOSED", "CANCELLED");
        seedOrder(unrelatedOwner, "PAID");
        seedBooking(unrelatedOwner, "OPEN", "LIVE");

        Set<UUID> ids = Set.of(protectedOwner, emptyOwner);
        var cartReasons = Map.of(
                protectedOwner, Set.of("CART_HISTORY", "ORDER_HISTORY"),
                emptyOwner, Set.<String>of());
        var bookingReasons = Map.of(
                protectedOwner, Set.of("BOOKING_HISTORY"),
                emptyOwner, Set.<String>of());
        assertThat(cart.blockingReasons(ids)).isEqualTo(cartReasons);
        assertThat(fulfilment.blockingReasons(ids)).isEqualTo(bookingReasons);

        cart.deleteSignupData(protectedOwner);
        fulfilment.deleteSignupData(protectedOwner);
        assertThat(cart.blockingReasons(ids)).isEqualTo(cartReasons);
        assertThat(fulfilment.blockingReasons(ids)).isEqualTo(bookingReasons);
    }

    @Test
    void acceptsAnEmptyBatch() {
        assertThat(cart.blockingReasons(Set.of())).isEmpty();
        assertThat(fulfilment.blockingReasons(Set.of())).isEmpty();
    }

    private void seedCart(UUID owner, String status) {
        jdbc.update("""
                insert into cart_items
                    (id, dtype, markup_id, owner_id, owner_type, adults, children,
                     created_at, status, valid_until, version)
                values (?, 'EXCURSION', ?, ?, 'CUSTOMER', 1, '[]'::jsonb,
                        current_timestamp, ?, current_timestamp, 0)
                """, UUID.randomUUID(), UUID.randomUUID(), owner, status);
    }

    private void seedOrder(UUID owner, String status) {
        UUID id = UUID.randomUUID();
        jdbc.update("""
                insert into orders
                    (id, owner_id, owner_type, created_at, payment_currency,
                     reference, status, valid_until)
                values (?, ?, 'CUSTOMER', current_timestamp, 'EUR', ?, ?,
                        current_timestamp)
                """, id, owner, id.toString(), status);
    }

    private void seedBooking(UUID owner, String status, String agreement) {
        UUID id = UUID.randomUUID();
        jdbc.update("""
                insert into fulfilment_bookings
                    (id, kind, owner_id, reference, status, agreement_status, version)
                values (?, 'EXCURSION', ?, ?, ?, ?, 0)
                """, id, owner, id.toString().replace("-", ""), status, agreement);
    }
}
