package com.example.demo.catalog.internal.application.usecases.commercial.bulk;

import com.example.demo.catalog.CommercialsEvent;
import com.example.demo.catalog.internal.domain.commercials.CommercialsException;
import com.example.demo.catalog.internal.domain.commercials.ExcursionCommercials;
import com.example.demo.catalog.internal.domain.commercials.ExcursionCommercialsRepository;
import com.example.demo.catalog.internal.domain.commercials.pricing.GroupBracket;
import com.example.demo.catalog.internal.domain.commercials.pricing.GroupBracketInput;
import com.example.demo.catalog.internal.domain.commercials.pricing.PriceRule;
import com.example.demo.catalog.internal.domain.commercials.pricing.PriceRuleInput;
import com.example.demo.catalog.internal.domain.commercials.pricing.PrivatePriceRule;
import com.example.demo.catalog.internal.domain.commercials.pricing.SharedPriceRule;
import com.example.demo.shared.annotations.UseCase;
import com.example.demo.shared.domain.Result;
import com.example.demo.shared.domain.money.Money;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.transaction.annotation.Transactional;

/**
 * Adjusts every active, type-matching price rule of the selected excursions by a percentage — the seasonal
 * reprice, in one atomic transaction. Immutability is honoured rule by rule: each adjusted rule is the ordinary
 * replace (old retired, adjusted twin created), so the price history reads exactly as if an admin had done it
 * by hand. {@code dryRun} previews every old → new figure without writing. All-or-nothing, like the bulk
 * stop-sale.
 */
@UseCase
public class BulkPriceAdjustmentUseCase {

    private final ExcursionCommercialsRepository repo;
    private final ApplicationEventPublisher events;

    public BulkPriceAdjustmentUseCase(ExcursionCommercialsRepository repo, ApplicationEventPublisher events) {
        this.repo = repo;
        this.events = events;
    }

    /** @param percentage signed (+10 = raise 10%, -5 = cut 5%); bounded sanity-checked at the controller. */
    public record Command(List<UUID> excursionIds, BigDecimal percentage, boolean dryRun) {
    }

    /** One rule's adjustment; {@code newRuleId} is null in a dry run. */
    public record Line(UUID excursionId, String slug, UUID ruleId, String before, String after, UUID newRuleId) {
    }

    @Transactional
    public Result<List<Line>, CommercialsException> execute(Command command) {
        try {
            BigDecimal factor = BigDecimal.ONE.add(
                    command.percentage().divide(BigDecimal.valueOf(100), 6, RoundingMode.HALF_UP));
            if (factor.signum() <= 0) {
                throw new CommercialsException.InvalidPriceRule(
                        "the adjustment would make prices zero or negative: " + command.percentage() + "%");
            }
            List<Line> lines = new ArrayList<>();
            for (UUID excursionId : command.excursionIds()) {
                ExcursionCommercials commercials = repo.findByIdForEdit(excursionId)
                        .orElseThrow(() -> new CommercialsException.CommercialsNotFound(excursionId));
                boolean changed = false;
                // Snapshot first: replace mutates the live list while we iterate.
                List<PriceRule> targets = commercials.priceRules().stream()
                        .filter(rule -> rule.isActive() && rule.matchesType(commercials.type()))
                        .toList();
                for (PriceRule rule : targets) {
                    PriceRuleInput adjusted = adjust(rule, factor);
                    if (command.dryRun()) {
                        lines.add(new Line(excursionId, commercials.slug(), rule.id(),
                                describe(rule), describeAdjusted(adjusted), null));
                        continue;
                    }
                    UUID newRuleId = commercials.replacePriceRule(rule.id(), adjusted);
                    changed = true;
                    lines.add(new Line(excursionId, commercials.slug(), rule.id(),
                            describe(rule), describeAdjusted(adjusted), newRuleId));
                }
                if (changed) {
                    repo.save(commercials);
                    events.publishEvent(new CommercialsEvent.Changed(excursionId));
                }
            }
            return Result.success(lines);
        } catch (CommercialsException ex) {
            return Result.failure(ex);
        }
    }

    /** The rule's input twin with every amount scaled by {@code factor} (currency-scale, HALF_UP). */
    private static PriceRuleInput adjust(PriceRule rule, BigDecimal factor) {
        String perPerson = null;
        List<GroupBracketInput> brackets = List.of();
        if (rule instanceof SharedPriceRule shared) {
            perPerson = scale(shared.pricePerPerson(), factor);
        } else if (rule instanceof PrivatePriceRule grouped) {
            brackets = grouped.brackets().stream()
                    .map(b -> new GroupBracketInput(b.paxFrom(), b.paxTo(),
                            scale(b.basePrice(), factor), scale(b.pricePerPerson(), factor)))
                    .toList();
        }
        return new PriceRuleInput(perPerson, brackets,
                rule.departureWindow().from(), rule.departureWindow().till(),
                rule.bookingWindow().from(), rule.bookingWindow().till(),
                rule.startTimeSet().values(), rule.priority().value());
    }

    private static String scale(Money amount, BigDecimal factor) {
        if (amount == null) {
            return null;
        }
        return amount.amount().multiply(factor)
                .setScale(amount.currency().fractionDigits(), RoundingMode.HALF_UP).toPlainString();
    }

    private static String describe(PriceRule rule) {
        if (rule instanceof SharedPriceRule shared) {
            return shared.pricePerPerson().toString() + " / person";
        }
        List<GroupBracket> brackets = ((PrivatePriceRule) rule).brackets();
        return brackets.size() + " bracket(s), from " + brackets.get(0).basePrice();
    }

    private static String describeAdjusted(PriceRuleInput input) {
        if (input.pricePerPerson() != null) {
            return input.pricePerPerson() + " / person";
        }
        return input.brackets().size() + " bracket(s), from " + input.brackets().get(0).basePrice();
    }
}
