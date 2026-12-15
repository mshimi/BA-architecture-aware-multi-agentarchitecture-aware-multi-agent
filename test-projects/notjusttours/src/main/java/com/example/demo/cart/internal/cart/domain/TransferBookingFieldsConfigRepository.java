package com.example.demo.cart.internal.cart.domain;

/**
 * Domain port over the global {@link TransferBookingFieldsConfig} singleton. {@link #findActiveOrDefault()} returns
 * the newest stored row, or the built-in {@link TransferBookingFieldsConfig#defaultConfig() default} when none exists.
 */
public interface TransferBookingFieldsConfigRepository {

    TransferBookingFieldsConfig findActiveOrDefault();

    TransferBookingFieldsConfig save(TransferBookingFieldsConfig config);
}
