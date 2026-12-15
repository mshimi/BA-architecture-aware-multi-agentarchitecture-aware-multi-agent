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
 * Returns the NET rate calendar for an excursion across a date range (the storefront rate card), delegating to
 * {@code Quoting.ratesForPeriod} on the loaded commercials. A {@link QuotingException.ExcursionNotFound} failure
 * when the excursion has no commercials.
 */
@UseCase
public class RatesForPeriodUseCase
        extends QuotingQueries<RatesForPeriodUseCase.Command, Result<RateCalendar, QuotingException>> {

    private final java.time.Clock clock;

    public RatesForPeriodUseCase(ExcursionCommercialsRepository commercials, java.time.Clock clock) {
        super(commercials);
        this.clock = clock;
    }

    /**
     * The rates query. Built via a factory so a command always carries resolved {@link QuotingRules}: pass none
     * for the default customer view, or explicit rules (e.g. {@link QuotingRules#forAdmin}). The constructor is
     * private.
     */
    public static final class Command {

        private final UUID excursionId;
        private final LocalDate from;
        private final LocalDate to;
        private final QuotingRules rules;

        private Command(UUID excursionId, LocalDate from, LocalDate to, QuotingRules rules) {
            this.excursionId = excursionId;
            this.from = from;
            this.to = to;
            // null = "the default customer rules" — resolved by the use case, which holds the clock the
            // default's "as of today" needs. A static factory cannot honestly answer what day it is.
            this.rules = rules;
        }

        /** With the default customer rules (offers + release on, as of today). */
        public static Command of(UUID excursionId, LocalDate from, LocalDate to) {
            return new Command(excursionId, from, to, null);
        }

        /** With explicit rules. */
        public static Command of(UUID excursionId, LocalDate from, LocalDate to, QuotingRules rules) {
            return new Command(excursionId, from, to, rules);
        }

        public UUID excursionId() {
            return excursionId;
        }

        public LocalDate from() {
            return from;
        }

        public LocalDate to() {
            return to;
        }

        public QuotingRules rules() {
            return rules;
        }
    }

    @Override
    public Result<RateCalendar, QuotingException> execute(Command command) {
        Optional<Quoting> quoting = load(command.excursionId());
        if (quoting.isEmpty()) {
            return Result.failure(new QuotingException.ExcursionNotFound(command.excursionId()));
        }
        QuotingRules rules = command.rules() != null ? command.rules()
                : QuotingRules.forCustomer(com.example.demo.shared.domain.time.BusinessTime.today(clock));
        // The publication gate (A1) — documented on the domain as "applied upstream by the quoting use case",
        // and until now applied by nobody. Admin previews opt out via QuotingRules.ignorePublished.
        if (!quoting.get().isPublished() && !rules.ignorePublished()) {
            return Result.failure(new QuotingException.NotPublished(command.excursionId()));
        }
        return Result.success(quoting.get().ratesForPeriod(
                command.from(), command.to(), rules.applyOffer(), rules.applyRelease(), rules.bookingDate(),
                clock.instant()));
    }
}