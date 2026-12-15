package com.example.demo.catalog.internal.domain.commercials;

import com.example.demo.shared.domain.time.BusinessTime;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;

/**
 * The quote context these tests pass since the domain stopped reading clocks of its own — one real
 * "now" per JVM, exactly the values the old hidden statics produced ({@code Instant.now()} +
 * the business-zone today), so every pre-existing expectation keeps meaning what it meant.
 */
final class TestTime {

    static final Instant NOW = Instant.now();
    static final LocalDate TODAY = BusinessTime.today(Clock.systemUTC());

    private TestTime() {
    }
}
