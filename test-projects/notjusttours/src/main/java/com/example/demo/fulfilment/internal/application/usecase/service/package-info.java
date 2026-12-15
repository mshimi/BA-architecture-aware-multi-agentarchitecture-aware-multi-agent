/**
 * The actions done to ONE sold thing beneath a booking — the supplier conversation, the outcome (completed,
 * no-show), the answers, the collection time, the money. Kind-agnostic like the domain commands
 * they carry ({@code ServiceOperation}, {@code MoneyAdjustment}): every use case loads the booking, hands it
 * the command through {@code Booking.operate}/{@code adjust} — the aggregate's single entry, where apply and
 * announce cannot be separated — and saves, which is what actually publishes.
 *
 * <p>{@code serviceId} names a transfer's ride; an excursion ignores it (one trip, nothing to address), and
 * the caller never has to know which kind it is holding.
 */
package com.example.demo.fulfilment.internal.application.usecase.service;
