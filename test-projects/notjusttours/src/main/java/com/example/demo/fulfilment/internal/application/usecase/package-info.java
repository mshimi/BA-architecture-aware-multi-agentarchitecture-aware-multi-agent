/**
 * What can be done to a booking after it exists — grouped by KIND.
 *
 * <p>{@code excursion} and {@code transfer}, because the two settle differently and always have: an excursion
 * booking is one trip for its whole life, so acting on the trip is acting on the booking; a transfer booking
 * is several rides that each settle with their own company, in their own currency, and are addressed one at
 * a time. Almost every rule that differs between them follows from that.
 *
 * <p>{@code booking} holds what the agreement itself owns — closing, reopening, anything that never has to
 * ask which kind it is. The moment a use case needs to know, it belongs in one of the other two.
 *
 * <p>This replaces a grouping by ACTOR ({@code customer} / {@code admin} / {@code supplier}), which said the
 * actor decided everything that mattered — how the booking is loaded, which gates apply, what may be touched.
 * That is still true and now has nowhere structural to live: it has to show in the class names and in the
 * gates each use case applies. Worth watching, because "the customer obeys the cancellation policy, ops may
 * override it" is a real distinction that a kind-shaped package will not make for you.
 *
 * <p>One action per class, named for the sentence it performs. The web layer stays a thin mapping onto these.
 */
package com.example.demo.fulfilment.internal.application.usecase;
