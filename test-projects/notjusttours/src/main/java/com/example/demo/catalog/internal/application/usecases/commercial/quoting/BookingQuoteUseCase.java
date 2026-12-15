package com.example.demo.catalog.internal.application.usecases.commercial.quoting;

import com.example.demo.catalog.internal.application.usecases.commercial.QuotingQueries;
import com.example.demo.catalog.internal.domain.commercials.BookingQuote;
import com.example.demo.catalog.internal.domain.commercials.BookingQuotationException;
import com.example.demo.catalog.internal.domain.commercials.BookingRequest;
import com.example.demo.catalog.internal.domain.commercials.ExcursionCommercialsRepository;
import com.example.demo.catalog.internal.domain.commercials.Quoting;
import com.example.demo.shared.annotations.UseCase;
import com.example.demo.shared.domain.Result;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;

/**
 * Resolves the fully-priced {@link BookingQuote} for a single booking — the commercials pricing plus the
 * excursion-level policies (child fares, transfer + area) — by delegating to {@code Quoting.bookingQuote} on the
 * loaded commercials. A {@link QuotingException.ExcursionNotFound} failure when the excursion has no commercials.
 * When the booking cannot be quoted the aggregate throws a {@link BookingQuotationException} carrying the reason
 * (required transfer with no area, or an unbookable / unpriceable departure), which propagates to the web layer.
 */
@UseCase
public class BookingQuoteUseCase
        extends QuotingQueries<BookingQuoteUseCase.Command, Result<BookingQuote, QuotingException>> {

    private final java.time.Clock clock;

    public BookingQuoteUseCase(ExcursionCommercialsRepository commercials, java.time.Clock clock) {
        super(commercials);
        this.clock = clock;
    }

    /**
     * The single-booking quote query — the excursion (by id <em>or</em> by canonical slug) and the booking request.
     * Built via a factory; ctor private. Exactly one of {@link #excursionId()} / {@link #slug()} is set.
     */
    public static final class Command {

        private final UUID excursionId;
        private final String slug;
        private final BookingRequest request;
        private final boolean ignorePublished;

        private Command(UUID excursionId, String slug, BookingRequest request, boolean ignorePublished) {
            this.excursionId = excursionId;
            this.slug = slug;
            this.request = request;
            this.ignorePublished = ignorePublished;
        }

        /** Quote the excursion identified by its id; unpublished excursions are refused. */
        public static Command of(UUID excursionId, BookingRequest request) {
            return of(excursionId, request, false);
        }

        /**
         * Quote by id, optionally allowing an unpublished excursion — the admin preview case, mirroring
         * {@code QuotingRules.ignorePublished} on the calendar queries. Never set from a storefront path.
         */
        public static Command of(UUID excursionId, BookingRequest request, boolean ignorePublished) {
            return new Command(Objects.requireNonNull(excursionId, "excursionId must not be null"), null, request,
                    ignorePublished);
        }

        /** Quote the excursion identified by its (canonical) slug — always gated on publication. */
        public static Command of(String slug, BookingRequest request) {
            return new Command(null, Objects.requireNonNull(slug, "slug must not be null"), request, false);
        }

        /** Whether an unpublished excursion may be quoted (admin preview only). */
        public boolean ignorePublished() {
            return ignorePublished;
        }

        public UUID excursionId() {
            return excursionId;
        }

        public String slug() {
            return slug;
        }

        public BookingRequest request() {
            return request;
        }
    }

    @Override
    public Result<BookingQuote, QuotingException> execute(Command command) {
        Optional<Quoting> quoting = command.excursionId() != null
                ? load(command.excursionId())
                : loadBySlug(command.slug());
        if (quoting.isEmpty()) {
            return Result.failure(command.excursionId() != null
                    ? new QuotingException.ExcursionNotFound(command.excursionId())
                    : new QuotingException.ExcursionNotFound(command.slug()));
        }
        // The publication gate (A1). Without it, anyone who knew or guessed a slug could price an unpublished
        // excursion and add it to a cart: this is the cart pricing path, and the slug lookup has no status filter.
        if (!quoting.get().isPublished() && !command.ignorePublished()) {
            return Result.failure(command.excursionId() != null
                    ? new QuotingException.NotPublished(command.excursionId())
                    : new QuotingException.NotPublished(command.slug()));
        }
        return Result.success(quoting.get().bookingQuote(command.request(), clock.instant()));
    }
}