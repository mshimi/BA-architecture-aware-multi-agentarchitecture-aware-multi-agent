package com.example.demo.pushnotification.domain;

/**
 * {@link NotificationType#PROMOTION} detail — a marketing message: its {@code headline} and an optional
 * {@code promoCode} the customer can redeem ({@code null} when the promo needs no code).
 */
public record PromotionPayload(String headline, String promoCode) implements Payload {
}
