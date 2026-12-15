package com.example.demo.cart;

import com.example.demo.shared.domain.money.Money;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

/**
 * The frozen snapshot of an ON-REQUEST order for the surfaces around the request conversation — the supplier
 * mail ("please confirm"), the customer mails (received / confirmed / declined), the admin work list. Money is
 * the line's frozen <em>sales</em> breakdown total in its own currency — nothing has been charged, so there is
 * no settlement to report; {@code status} is the order status name ({@code CONFIRMATION_REQUESTED} /
 * {@code CONFIRMED} / {@code DECLINED} / {@code EXPIRED} / …) so a late consumer can see where the request
 * stands now.
 */
public record RequestedOrder(UUID orderId, String reference, UUID ownerId, String status,
        Instant requestedAt, Instant answerUntil, Instant confirmedUntil, String answerNote,
        List<Line> lines) {

    public RequestedOrder {
        lines = lines == null ? List.of() : List.copyOf(lines);
    }

    /**
     * One requested excursion line. {@code supplierId} and {@code title} resolve through the live card and may
     * be {@code null} when the card is gone (consumers fall back to the frozen slug); {@code pickup} is the
     * frozen pickup place ({@code null} when the guest meets on location).
     */
    public record Line(UUID itemId, UUID excursionId, String excursionSlug,
            com.example.demo.shared.domain.i18n.Translated<String> title, UUID supplierId,
            LocalDate departureDate, String timeSlot, String zoneId, Party party, Money sales,
            PickupSnapshot pickup, BookingFields bookingFields) {
    }
}
