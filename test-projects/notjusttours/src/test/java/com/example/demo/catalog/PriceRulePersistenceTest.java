package com.example.demo.catalog;

import static org.assertj.core.api.Assertions.assertThat;

import com.example.demo.catalog.internal.domain.commercials.pricing.GroupBracket;
import com.example.demo.catalog.internal.domain.commercials.pricing.GroupBracketInput;
import com.example.demo.catalog.internal.domain.commercials.pricing.PriceRule;
import com.example.demo.catalog.internal.domain.commercials.pricing.PriceRuleInput;
import com.example.demo.catalog.internal.domain.commercials.pricing.PriceRuleStatus;
import com.example.demo.catalog.internal.domain.commercials.pricing.PrivatePriceRule;
import com.example.demo.catalog.internal.domain.commercials.pricing.SharedPriceRule;
import com.example.demo.catalog.internal.domain.excursion.ExcursionType;
import com.example.demo.shared.domain.money.Currency;
import jakarta.persistence.EntityManager;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.transaction.annotation.Transactional;

/**
 * Persistence round-trip for the {@link PriceRule} SINGLE_TABLE hierarchy against a real PostgreSQL
 * (Testcontainers): proves the embedded {@code DepartureWindow} / {@code BookingWindow} columns and the
 * {@code StartTimes} jsonb value object survive a write + reload, and that each subclass is stored / fetched
 * polymorphically by its {@code kind} discriminator.
 */
@SpringBootTest
class PriceRulePersistenceTest {

    @Autowired
    EntityManager em;

    @Test
    @Transactional
    void sharedRuleRoundTripsWindowsAndStartTimes() {
        PriceRule rule = PriceRule.create(UUID.randomUUID(), ExcursionType.SHARED, Currency.EUR,
                new PriceRuleInput("50.00", List.of(),
                        LocalDate.of(2026, 1, 1), null,         // departure: open-ended
                        null, null,                             // booking: unbounded
                        List.of("14:00", "09:00"), 0));         // start times: out of order on purpose
        UUID id = rule.id();
        em.persist(rule);
        em.flush();
        em.clear();

        PriceRule loaded = em.find(PriceRule.class, id);
        assertThat(loaded).isInstanceOf(SharedPriceRule.class);
        assertThat(loaded.departureWindow().from()).isEqualTo(LocalDate.of(2026, 1, 1));
        assertThat(loaded.departureWindow().till()).isNull();
        assertThat(loaded.bookingWindow().isUnbounded()).isTrue();
        assertThat(loaded.status()).isEqualTo(PriceRuleStatus.ACTIVE); // status enum round-trips
        assertThat(loaded.isActive()).isTrue();
        assertThat(loaded.priority().value()).isEqualTo(100); // embedded Priority (0 → default 100) round-trips
        // the StartTimes VO round-trips as a canonical, ascending JSON array
        assertThat(loaded.startTimeSet().values()).containsExactly("09:00", "14:00");
        assertThat(((SharedPriceRule) loaded).pricePerPerson().amount()).isEqualByComparingTo("50.00");
    }

    @Test
    @Transactional
    void privateRuleRoundTripsBoundedWindowsAndBrackets() {
        PriceRule rule = PriceRule.create(UUID.randomUUID(), ExcursionType.PRIVATE, Currency.EUR,
                new PriceRuleInput(null,
                        List.of(new GroupBracketInput(1, 4, "200.00", "25.00"),
                                new GroupBracketInput(5, null, "350.00", null)), // second bracket: flat-only (perHead → 0)
                        LocalDate.of(2026, 1, 1), LocalDate.of(2026, 12, 31),   // departure: bounded
                        LocalDate.of(2025, 12, 1), LocalDate.of(2026, 11, 30),  // booking: bounded
                        List.of(), 0));                                          // start times: empty (every slot)
        UUID id = rule.id();
        em.persist(rule);
        em.flush();
        em.clear();

        PriceRule loaded = em.find(PriceRule.class, id);
        assertThat(loaded).isInstanceOf(PrivatePriceRule.class);
        assertThat(loaded.departureWindow().till()).isEqualTo(LocalDate.of(2026, 12, 31));
        assertThat(loaded.bookingWindow().from()).isEqualTo(LocalDate.of(2025, 12, 1));
        assertThat(loaded.bookingWindow().till()).isEqualTo(LocalDate.of(2026, 11, 30));
        assertThat(loaded.startTimeSet().isEmpty()).isTrue();

        List<GroupBracket> brackets = ((PrivatePriceRule) loaded).brackets();
        assertThat(brackets).hasSize(2);
        assertThat(brackets.get(0).paxFrom()).isEqualTo(1);
        assertThat(brackets.get(0).basePrice().amount()).isEqualByComparingTo("200.00");
        assertThat(brackets.get(0).pricePerPerson().amount()).isEqualByComparingTo("25.00"); // per-head part round-trips
        assertThat(brackets.get(1).pricePerPerson().amount()).isEqualByComparingTo("0.00"); // null input → zero
        assertThat(brackets.get(1).paxTo()).isNull(); // open-ended top bracket
    }
}
