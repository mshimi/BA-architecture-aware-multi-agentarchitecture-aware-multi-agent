package com.example.demo.catalog.internal.application.usecases.commercial.quoting;

import com.example.demo.catalog.internal.application.usecases.commercial.QuotingQueries;
import com.example.demo.catalog.internal.domain.commercials.ExcursionCommercialsRepository;
import com.example.demo.catalog.internal.domain.commercials.Quoting;
import com.example.demo.catalog.internal.domain.commercials.RateCalendar;
import com.example.demo.shared.annotations.UseCase;
import com.example.demo.shared.domain.Result;
import java.time.LocalDate;
import java.util.Optional;
import java.util.UUID;

/**
 * Returns the showcase "from" departure for an excursion — the cheapest bookable rate across the config's rate
 * window — delegating to {@code Quoting.cheapestRate} on the loaded commercials. A success carries an empty
 * {@link Optional} when nothing is sellable in the window; a {@link QuotingException.ExcursionNotFound} failure
 * when the excursion has no commercials.
 */
@UseCase
public class CheapestRateUseCase
        extends QuotingQueries<CheapestRateUseCase.Command, Result<Optional<RateCalendar.Departure>, QuotingException>> {

    private final java.time.Clock clock;

    public CheapestRateUseCase(ExcursionCommercialsRepository commercials, java.time.Clock clock) {
        super(commercials);
        this.clock = clock;
    }

    /**
     * The cheapest-rate query. Built via a factory so a command always carries resolved {@link QuotingRules}: pass
     * none for the default customer view, or explicit rules (e.g. {@link QuotingRules#forAdmin}). The constructor
     * is private.
     */
    public static final class Command {

        private final UUID excursionId;
        private final LocalDate from;
        private final QuotingRules rules;

        private Command(UUID excursionId, LocalDate from, QuotingRules rules) {
            this.excursionId = excursionId;
            this.from = from;
            // null = "the default customer rules" — resolved by the use case, which holds the clock.
            this.rules = rules;
        }

        /** With the default customer rules (offers + release on, as of today). */
        public static Command of(UUID excursionId, LocalDate from) {
            return new Command(excursionId, from, null);
        }

        /** With explicit rules. */
        public static Command of(UUID excursionId, LocalDate from, QuotingRules rules) {
            return new Command(excursionId, from, rules);
        }

        public UUID excursionId() {
            return excursionId;
        }

        public LocalDate from() {
            return from;
        }

        public QuotingRules rules() {
            return rules;
        }
    }

    @Override
    public Result<Optional<RateCalendar.Departure>, QuotingException> execute(Command command) {
        Optional<Quoting> quoting = load(command.excursionId());
        if (quoting.isEmpty()) {
            return Result.failure(new QuotingException.ExcursionNotFound(command.excursionId()));
        }
        QuotingRules rules = command.rules() != null ? command.rules()
                : QuotingRules.forCustomer(com.example.demo.shared.domain.time.BusinessTime.today(clock));
        // The publication gate (A1); admin previews opt out via QuotingRules.ignorePublished.
        if (!quoting.get().isPublished() && !rules.ignorePublished()) {
            return Result.failure(new QuotingException.NotPublished(command.excursionId()));
        }
        return Result.success(quoting.get().cheapestRate(command.from(), rules.bookingDate(), clock.instant()));
    }
}