package com.example.demo.pushnotification.domain;

/**
 * {@link NotificationType#BOOKING_UPDATE} detail — which booking changed ({@code bookingReference}) and a short
 * {@code change} describing it (confirmed / rescheduled / cancelled …).
 */
public record BookingUpdatePayload(String bookingReference, String change) implements Payload {
}
