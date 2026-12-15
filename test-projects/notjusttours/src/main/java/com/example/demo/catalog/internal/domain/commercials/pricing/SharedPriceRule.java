package com.example.demo.catalog.internal.domain.commercials.pricing;

import com.example.demo.catalog.internal.domain.commercials.CommercialsException;
import com.example.demo.catalog.internal.domain.commercials.kernel.Priority;
import com.example.demo.catalog.internal.domain.commercials.kernel.StartTimes;
import com.example.demo.catalog.internal.domain.excursion.ExcursionType;
import com.example.demo.shared.domain.money.Currency;
import com.example.demo.shared.domain.money.Money;
import jakarta.persistence.AttributeOverride;
import jakarta.persistence.AttributeOverrides;
import jakarta.persistence.Column;
import jakarta.persistence.DiscriminatorValue;
import jakarta.persistence.Embedded;
import jakarta.persistence.Entity;
import java.math.BigDecimal;
import java.util.Optional;
import java.util.UUID;
import lombok.AccessLevel;
import lombok.NoArgsConstructor;

/**
 * The per-person {@link PriceRule} for a Shared excursion: a single NET price per participant — the whole party
 * pays this rate per head. Selected when the excursion's type is priced per person.
 */
@Entity
@DiscriminatorValue("PER_PERSON")
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class SharedPriceRule extends PriceRule {

    @Embedded
    @AttributeOverrides({
        @AttributeOverride(name = "amount", column = @Column(name = "price_per_person_amount")),
        @AttributeOverride(name = "currency", column = @Column(name = "price_per_person_currency", length = 3))
    })
    private Money pricePerPerson;

    private SharedPriceRule(UUID id, UUID excursionId, DepartureWindow departure, BookingWindow booking,
            StartTimes startTimes, Priority priority, Money pricePerPerson) {
        super(id, excursionId, departure, booking, startTimes, priority);
        this.pricePerPerson = pricePerPerson;
    }

    /** Build a per-person rule from the common state + the input's per-person price (must carry no brackets). */
    static SharedPriceRule create(UUID id, UUID excursionId, DepartureWindow departure, BookingWindow booking,
            StartTimes startTimes, Priority priority, Currency currency, PriceRuleInput in) {
        if (!in.brackets().isEmpty()) {
            throw new CommercialsException.InvalidPriceRule("a Shared rule must not carry group brackets");
        }
        return new SharedPriceRule(id, excursionId, departure, booking, startTimes, priority,
                parseAmount(in.pricePerPerson(), currency));
    }

    @Override
    public Optional<Money> baseCost(Party party) {
        int pax = party.pax();
        if (pax <= 0) {
            return Optional.empty();
        }
        return Optional.of(Money.of(
                pricePerPerson.amount().multiply(BigDecimal.valueOf(pax)), pricePerPerson.currency()));
    }

    @Override
    public boolean matchesType(ExcursionType type) {
        return type.pricedPerPerson();
    }

    public Money pricePerPerson() {
        return pricePerPerson;
    }
}
