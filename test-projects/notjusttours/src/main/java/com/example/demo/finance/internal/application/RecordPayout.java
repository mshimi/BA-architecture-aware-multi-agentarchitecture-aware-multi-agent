package com.example.demo.finance.internal.application;

import com.example.demo.finance.internal.domain.revenue.Payout;
import com.example.demo.finance.internal.domain.revenue.PayoutException;
import com.example.demo.finance.internal.domain.revenue.PayoutRepository;
import com.example.demo.finance.internal.domain.revenue.Revenue;
import com.example.demo.finance.internal.domain.revenue.RevenueRepository;
import com.example.demo.finance.internal.domain.revenue.RevenueStatus;
import com.example.demo.shared.annotations.UseCase;
import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.util.Collection;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;
import org.springframework.transaction.annotation.Transactional;

/**
 * Record one manual Stripe transfer against the revenues it covered — the reconciliation the accountant
 * performs, since Stripe keeps no link between a manual payout and the charges it drains.
 *
 * <p>The check is strict: the system sums what the selected bookings should bring (each revenue's EUR net
 * less its refunds, signed) and refuses anything that does not match the entered amount to the cent. A
 * mismatch is not an inconvenience to smooth over — it means the selection or the transfer is wrong, and
 * recording it anyway would put a lie in the books.
 */
@UseCase("financeRecordPayout")
public class RecordPayout {

    private final RevenueRepository revenues;
    private final PayoutRepository payouts;
    private final Clock clock;
    private final org.springframework.context.ApplicationEventPublisher events;

    RecordPayout(RevenueRepository revenues, PayoutRepository payouts, Clock clock,
            org.springframework.context.ApplicationEventPublisher events) {
        this.revenues = revenues;
        this.payouts = payouts;
        this.clock = clock;
        this.events = events;
    }

    @Transactional
    public Result execute(Command command) {
        payouts.findByTransactionId(command.transactionId()).ifPresent(existing -> {
            throw new PayoutException.DuplicateTransaction(command.transactionId());
        });

        Set<String> requested = new LinkedHashSet<>(command.bookingReferences());
        List<Revenue> selected = revenues.findByBookingReferenceIn(requested);
        Set<String> found = selected.stream().map(Revenue::bookingReference).collect(Collectors.toSet());
        Set<String> missing = requested.stream()
                .filter(reference -> !found.contains(reference))
                .collect(Collectors.toCollection(LinkedHashSet::new));
        if (!missing.isEmpty()) {
            throw new PayoutException.UnknownBookings(missing);
        }

        BigDecimal expected = BigDecimal.ZERO;
        List<CoveredBooking> covered = new java.util.ArrayList<>(selected.size());
        for (Revenue revenue : selected) {
            if (revenue.status() == RevenueStatus.COLLECTED) {
                throw new PayoutException.AlreadyCollected(revenue.bookingReference(), revenue.payoutId());
            }
            BigDecimal collectable = revenue.collectableEur();
            if (collectable == null) {
                throw new PayoutException.Unreconcilable(revenue.bookingReference());
            }
            expected = expected.add(collectable);
            covered.add(new CoveredBooking(revenue.bookingReference(), collectable));
        }
        if (expected.compareTo(command.amountEur()) != 0) {
            throw new PayoutException.AmountMismatch(expected, command.amountEur());
        }

        Instant now = clock.instant();
        Payout payout = payouts.save(Payout.received(command.transactionId(), command.amountEur(),
                command.receivedAt(), command.recordedBy(), now));
        for (Revenue revenue : selected) {
            revenue.collected(payout, now);
            revenues.save(revenue);
        }
        events.publishEvent(new com.example.demo.finance.FinanceEvent.PayoutRecorded(payout.id(),
                payout.transactionId(), payout.amountEur().toPlainString(), command.recordedBy(), now));
        return new Result(payout.id(), payout.transactionId(), payout.amountEur(), payout.receivedAt(),
                List.copyOf(covered));
    }

    /** One transfer as the bank shows it, and the bookings the accountant says it covered. */
    public record Command(String transactionId, BigDecimal amountEur, Instant receivedAt,
            Collection<String> bookingReferences, UUID recordedBy) {
    }

    /** What was recorded — the payout and the bookings now marked collected against it. */
    public record Result(UUID payoutId, String transactionId, BigDecimal amountEur, Instant receivedAt,
            List<CoveredBooking> covered) {
    }

    /** One booking's share of the transfer — its collectable EUR at the moment of recording. */
    public record CoveredBooking(String bookingReference, BigDecimal contributionEur) {
    }
}
