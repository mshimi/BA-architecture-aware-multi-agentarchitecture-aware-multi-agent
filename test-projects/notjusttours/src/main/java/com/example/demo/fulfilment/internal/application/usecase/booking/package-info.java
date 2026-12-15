/**
 * What can be done to a booking whatever kind it is.
 *
 * <p>The actions that belong to the agreement rather than to the service under it — closing it, reopening it,
 * the things {@code Booking} itself owns. They live here precisely because they do NOT need to know whether
 * there is one trip or three rides beneath them.
 *
 * <p>The test for whether something belongs here: if the code would have to ask what kind of booking it is,
 * it belongs in {@code excursion} or {@code transfer} instead. An action that settles money is almost always
 * kind-shaped, because a transfer's rides settle separately and an excursion's trip does not.
 *
 * <p>One action per class, named for the sentence it performs. The web layer stays a thin mapping onto these.
 */
package com.example.demo.fulfilment.internal.application.usecase.booking;
