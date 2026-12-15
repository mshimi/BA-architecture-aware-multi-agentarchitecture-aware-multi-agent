/**
 * What happened on the day — the outcomes a service reaches by being delivered rather than by being called off.
 *
 * <p>Kept apart from {@code cancellation} because the difference is the whole point: a cancellation is a
 * service that never ran, a no-show is one that did and was not taken. One set of columns for both would erase
 * the distinction that decides the money on both sides.
 */
package com.example.demo.fulfilment.internal.domain.operations;
