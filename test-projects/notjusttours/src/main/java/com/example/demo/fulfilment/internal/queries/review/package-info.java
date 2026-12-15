/**
 * The review module's read side — the {@code BookingReviewFacts} port answered from the booking aggregate.
 * One question only: is this customer's excursion booking reviewable, and what subject was frozen on it.
 * Owner-scoped like {@code ..queries.customer}, and just as deliberately narrow: nothing here says anything
 * the customer could not already see, plus the one supplier id the review row must carry.
 */
package com.example.demo.fulfilment.internal.queries.review;
