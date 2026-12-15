package com.example.demo.catalog.internal.domain.commercials.pricing;

import com.example.demo.catalog.internal.domain.commercials.CommercialsException;
import com.example.demo.catalog.internal.domain.commercials.kernel.Priority;
import com.example.demo.catalog.internal.domain.commercials.kernel.StartTimes;
import com.example.demo.catalog.internal.domain.excursion.ExcursionType;
import com.example.demo.shared.domain.money.Currency;
import com.example.demo.shared.domain.money.Money;
import jakarta.persistence.Column;
import jakarta.persistence.DiscriminatorValue;
import jakarta.persistence.Entity;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import lombok.AccessLevel;
import lombok.NoArgsConstructor;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

/**
 * The group-bracket {@link PriceRule} for a Private excursion: an ordered (pax-ascending) set of group-size
 * brackets. The group size selects the bracket, which then prices the party as {@code basePrice + pricePerPerson ×
 * pax} (a flat whole-group amount plus an optional per-head rate — see {@link GroupBracket#priceFor}). Selected when
 * the excursion's type uses group brackets.
 */
@Entity
@DiscriminatorValue("GROUP_BRACKETS")
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class PrivatePriceRule extends PriceRule {

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "brackets")
    private List<GroupBracket> brackets = new ArrayList<>();

    private PrivatePriceRule(UUID id, UUID excursionId, DepartureWindow departure, BookingWindow booking,
            StartTimes startTimes, Priority priority, List<GroupBracket> brackets) {
        super(id, excursionId, departure, booking, startTimes, priority);
        this.brackets = new ArrayList<>(brackets);
    }

    /**
     * Build a group-bracket rule from the common state + the input's brackets (validated + canonically ordered).
     * A Private rule is priced by its brackets only, so it must not carry a per-person price — the reciprocal of
     * {@link SharedPriceRule#create}'s "no brackets" check, keeping the structure coherent with the excursion type.
     */
    static PrivatePriceRule create(UUID id, UUID excursionId, DepartureWindow departure, BookingWindow booking,
            StartTimes startTimes, Priority priority, Currency currency, PriceRuleInput in) {
        if (in.pricePerPerson() != null && !in.pricePerPerson().isBlank()) {
            throw new CommercialsException.InvalidPriceRule("a Private rule must not carry a per-person price");
        }
        return new PrivatePriceRule(id, excursionId, departure, booking, startTimes, priority,
                buildBrackets(in.brackets(), currency));
    }

    @Override
    public Optional<Money> baseCost(Party party) {
        int size = party.groupSize();
        if (size <= 0) {
            return Optional.empty();
        }
        return bracketFor(size).map(b -> b.priceFor(size));
    }

    @Override
    public boolean matchesType(ExcursionType type) {
        return type.usesGroupBrackets();
    }

    /** The bracket covering the given group size, if any. */
    public Optional<GroupBracket> bracketFor(int pax) {
        return brackets.stream().filter(b -> b.covers(pax)).findFirst();
    }

    public List<GroupBracket> brackets() {
        return List.copyOf(brackets);
    }

    /**
     * Validate and canonically order (pax ascending) the group brackets, rejecting overlapping pax ranges and
     * assigning each a sort order by position. At least one bracket is required.
     */
    private static List<GroupBracket> buildBrackets(List<GroupBracketInput> inputs, Currency currency) {
        if (inputs.isEmpty()) {
            throw new CommercialsException.InvalidPriceRule("a Private rule requires at least one group bracket");
        }
        List<GroupBracketInput> ordered = new ArrayList<>(inputs);
        ordered.sort(Comparator.comparingInt(GroupBracketInput::paxFrom));

        List<GroupBracket> built = new ArrayList<>(ordered.size());
        int prevTo = 0;          // highest pax covered so far
        boolean prevOpen = false; // a previous bracket had an open upper end
        int sortOrder = 0;
        for (GroupBracketInput in : ordered) {
            if (in.paxFrom() < 1) {
                throw new CommercialsException.InvalidPriceRule("a bracket must start at pax >= 1");
            }
            if (in.paxTo() != null && in.paxTo() < in.paxFrom()) {
                throw new CommercialsException.InvalidPriceRule("a bracket's upper pax is below its lower pax");
            }
            if (prevOpen || in.paxFrom() <= prevTo) {
                throw new CommercialsException.InvalidPriceRule("group brackets must not overlap");
            }
            built.add(new GroupBracket(in.paxFrom(), in.paxTo(), parseAmount(in.basePrice(), currency),
                    parseAmountOrZero(in.pricePerPerson(), currency), sortOrder++));
            if (in.paxTo() == null) {
                prevOpen = true;
            } else {
                prevTo = in.paxTo();
            }
        }
        return built;
    }
}
