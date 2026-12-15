package com.example.demo.admin.internal.application.auditlog;

import static org.assertj.core.api.Assertions.assertThat;

import com.example.demo.admin.AdminEvent;
import com.example.demo.admin.internal.domain.auditlog.AuditAction;
import com.example.demo.admin.internal.domain.auditlog.AuditEntry;
import com.example.demo.admin.internal.domain.auditlog.AuditEntryRepository;
import com.example.demo.credit.CreditEvent;
import com.example.demo.finance.FinanceEvent;
import com.example.demo.fulfilment.FulfilmentEvent;
import com.example.demo.fulfilment.TripEvent;
import com.example.demo.shared.domain.money.Currency;
import com.example.demo.shared.domain.money.Money;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;

/**
 * The trail over an in-memory repository, through the real listeners: what lands, with which actor and
 * detail; what deliberately does NOT (system debts, non-admin cancellations); and the property the whole
 * design leans on — a redelivered event appends nothing, because a forensic trail must not count one act
 * twice.
 */
class AuditTrailTest {

    private static final Instant AT = Instant.parse("2026-09-06T10:00:00Z");
    private static final UUID ACTOR = UUID.randomUUID();

    private final InMemoryEntries entries = new InMemoryEntries();
    private final RecordAuditEntryUseCase record = new RecordAuditEntryUseCase(entries);
    private final AdminAuditListener adminListener = new AdminAuditListener(record);
    private final FinanceAuditListener financeListener = new FinanceAuditListener(record);
    private final CreditAuditListener creditListener = new CreditAuditListener(record);
    private final FulfilmentAuditListener fulfilmentListener = new FulfilmentAuditListener(record);

    static class InMemoryEntries implements AuditEntryRepository {
        final List<AuditEntry> rows = new ArrayList<>();

        @Override
        public AuditEntry save(AuditEntry entry) {
            if (existsByDedupeKey(entry.dedupeKey())) {
                throw new IllegalStateException("unique dedupe_key violated: " + entry.dedupeKey());
            }
            rows.add(entry);
            return entry;
        }

        @Override
        public boolean existsByDedupeKey(String dedupeKey) {
            return rows.stream().anyMatch(row -> row.dedupeKey().equals(dedupeKey));
        }
    }

    @Test
    void anAdminActLandsWithActorTargetAndTheEventsOwnClock() {
        UUID target = UUID.randomUUID();
        adminListener.on(new AdminEvent.AdminProvisioned(target, ACTOR, AT));

        assertThat(entries.rows).hasSize(1);
        AuditEntry entry = entries.rows.getFirst();
        assertThat(entry.action()).isEqualTo(AuditAction.ADMIN_PROVISIONED);
        assertThat(entry.actorId()).isEqualTo(ACTOR);
        assertThat(entry.targetType()).isEqualTo("ADMIN");
        assertThat(entry.targetId()).isEqualTo(target.toString());
        assertThat(entry.occurredAt()).isEqualTo(AT);
        assertThat(entry.recordedAt()).isNotNull();
    }

    @Test
    void aRedeliveredEventAppendsNothing() {
        UUID target = UUID.randomUUID();
        AdminEvent.AdminRevoked event = new AdminEvent.AdminRevoked(target, ACTOR, AT);

        adminListener.on(event);
        adminListener.on(event);

        assertThat(entries.rows).hasSize(1);
    }

    @Test
    void thePlatformsOwnActsCarryANullActor() {
        adminListener.on(new AdminEvent.AdminProvisioned(UUID.randomUUID(), null, AT));

        assertThat(entries.rows.getFirst().actorId()).isNull();
    }

    @Test
    void financeMoneyMovesLandWithTheirFigures() {
        UUID payoutId = UUID.randomUUID();
        financeListener.on(new FinanceEvent.PayoutRecorded(payoutId, "tx-77", "1250.00", ACTOR, AT));

        AuditEntry entry = entries.rows.getFirst();
        assertThat(entry.action()).isEqualTo(AuditAction.PAYOUT_RECORDED);
        assertThat(entry.targetType()).isEqualTo("PAYOUT");
        assertThat(entry.targetId()).isEqualTo(payoutId.toString());
        assertThat(entry.detail()).containsEntry("transactionId", "tx-77").containsEntry("amountEur", "1250.00");
    }

    @Test
    void aPayoutDecisionRecordsItsOutcome() {
        UUID request = UUID.randomUUID();
        creditListener.on(new CreditEvent.PayoutRequestDecided(request, UUID.randomUUID(), false, ACTOR, AT));

        AuditEntry entry = entries.rows.getFirst();
        assertThat(entry.action()).isEqualTo(AuditAction.PAYOUT_REQUEST_DECIDED);
        assertThat(entry.targetId()).isEqualTo(request.toString());
        assertThat(entry.detail()).containsEntry("outcome", "rejected");
    }

    @Test
    void aSystemComputedDebtStaysOutOfTheTrail() {
        fulfilmentListener.on(new FulfilmentEvent.CustomerOwedMoney(UUID.randomUUID(), "BKG-AUD1",
                UUID.randomUUID(), null, UUID.randomUUID(), UUID.randomUUID(),
                Money.of(new BigDecimal("25.00"), Currency.EUR), null,
                FulfilmentEvent.CustomerOwedMoney.Reason.CANCELLATION, null, null, AT));

        assertThat(entries.rows).isEmpty();
    }

    @Test
    void anOperatorsCompensationLandsWithoutNullDetailNoise() {
        fulfilmentListener.on(new FulfilmentEvent.CustomerOwedMoney(UUID.randomUUID(), "BKG-AUD2",
                UUID.randomUUID(), null, UUID.randomUUID(), UUID.randomUUID(),
                Money.of(new BigDecimal("40.00"), Currency.USD), null,
                FulfilmentEvent.CustomerOwedMoney.Reason.COMPENSATION, ACTOR, null, AT));

        AuditEntry entry = entries.rows.getFirst();
        assertThat(entry.action()).isEqualTo(AuditAction.MONEY_OWED);
        assertThat(entry.detail()).containsEntry("amount", "40.00 USD").containsEntry("reason", "COMPENSATION");
        assertThat(entry.detail()).doesNotContainKey("note"); // null values are dropped, not stored as "null"
    }

    @Test
    void onlyAnAdminsCancellationIsPrivilege() {
        fulfilmentListener.on(cancelled(TripEvent.Role.CUSTOMER));
        assertThat(entries.rows).isEmpty();

        fulfilmentListener.on(cancelled(TripEvent.Role.ADMIN));
        AuditEntry entry = entries.rows.getFirst();
        assertThat(entry.action()).isEqualTo(AuditAction.TRIP_CANCELLED);
        assertThat(entry.detail()).containsEntry("refundToCustomer", "30.00 EUR").containsEntry("note", "storm");
    }

    private static TripEvent.TripCancelled cancelled(TripEvent.Role role) {
        return new TripEvent.TripCancelled("BKG-AUD3", UUID.randomUUID(), UUID.randomUUID(),
                UUID.randomUUID(), UUID.randomUUID(), Money.of(new BigDecimal("30.00"), Currency.EUR),
                Money.of(new BigDecimal("0.00"), Currency.EUR), null, null, false, false, true,
                ACTOR, role, "storm", AT);
    }
}
