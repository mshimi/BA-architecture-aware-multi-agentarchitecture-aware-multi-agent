/**
 * What can be done to an excursion booking after it exists.
 *
 * <p>One trip, for the booking's whole life — so a use case here acts on the booking and its trip as one
 * thing, and cancelling the trip is cancelling the booking. That is the difference from {@code transfer},
 * where a booking has several rides that settle separately.
 *
 * <p>One action per class, named for the sentence it performs. The web layer stays a thin mapping onto these.
 */
package com.example.demo.fulfilment.internal.application.usecase.excursion;
