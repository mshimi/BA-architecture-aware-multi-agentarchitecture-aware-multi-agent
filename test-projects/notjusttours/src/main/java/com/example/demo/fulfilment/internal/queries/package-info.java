/**
 * The module's read side, split by audience like the web layer it serves: {@code admin} (the back
 * office's list rows, the shared booking detail and its mapper) and {@code customer} (a customer's own
 * bookings). Readers run {@code @Transactional(readOnly = true)} and do all projection mapping inside
 * the read transaction — open-in-view is off and the aggregates' children are lazy, so a view assembled
 * after the transaction would blow up on first touch.
 *
 * <p>Moved out of {@code internal.web} (2026-08-03): controllers now hold no repository and no mapping —
 * they translate HTTP to a reader call, matching the {@code transfers}/{@code review} queries shape.
 */
package com.example.demo.fulfilment.internal.queries;
