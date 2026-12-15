package com.example.demo.pushnotification.domain;

import java.time.LocalDateTime;

/**
 * {@link NotificationType#PICKUP_INFO} detail — the booking whose pickup was set ({@code bookingReference}), the
 * confirmed {@code pickupAt} moment and the {@code pickupPoint} where the customer waits.
 */
public record PickupInfoPayload(String bookingReference, LocalDateTime pickupAt, String pickupPoint)
        implements Payload {
}
