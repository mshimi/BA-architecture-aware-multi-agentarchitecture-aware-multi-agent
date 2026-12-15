/**
 * Every figure in the module, and all of the arithmetic on them.
 *
 * <p>{@code Sales} is what the customer pays; {@code Cost} is what a supplier is owed, in THAT supplier's own
 * currency. They are never added together and never converted — a booking with three rides settles in three
 * currencies, and flattening them would be a lie the module refuses to tell.
 *
 * <p>{@code Settlement} is the one place a cancellation's four figures are worked out. It exists because that
 * arithmetic had been copied verbatim into three classes and the copies had begun to drift. Nothing outside
 * this package does {@code BigDecimal} maths.
 */
package com.example.demo.fulfilment.internal.domain.money;
