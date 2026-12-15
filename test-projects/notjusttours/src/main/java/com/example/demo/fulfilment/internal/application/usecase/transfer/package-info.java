/**
 * What can be done to a transfer booking after it exists.
 *
 * <p>A booking has several rides and each settles on its own — an outbound and a return can be run by
 * different companies billing in different currencies. So a use case here nearly always addresses ONE ride,
 * by id, and there is deliberately no whole-booking figure to act on: a sum across the rides would be a lie.
 *
 * <p>One action per class, named for the sentence it performs. The web layer stays a thin mapping onto these.
 */
package com.example.demo.fulfilment.internal.application.usecase.transfer;
