package com.example.demo.credit.internal.application.impl;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.example.demo.credit.internal.domain.CreditAccountEvent;
import com.example.demo.credit.internal.domain.CreditException;
import com.example.demo.credit.internal.domain.CreditLot;
import com.example.demo.credit.internal.domain.CustomerCreditAccount;
import com.example.demo.credit.internal.domain.CustomerCreditAccountRepository;
import com.example.demo.credit.internal.domain.CustomerCreditAccountStatus;
import com.example.demo.credit.internal.domain.GrantSource;
import com.example.demo.credit.internal.domain.LotState;
import com.example.demo.credit.internal.external.PaymentsGateway;
import com.example.demo.shared.domain.money.Currency;
import com.example.demo.shared.domain.money.Money;
import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

/**
 * The operator's three commands. Above all: a cash-out VERIFIES the payment refund before it writes — the
 * record follows the money — and a freeze finally leaves a record of who froze what, when, and why.
 */
class AdministerCreditUseCaseTest {

    private static final Instant NOW = Instant.parse("2026-08-01T10:00:00Z");
    private static final UUID CUSTOMER = UUID.randomUUID();
    private static final UUID ADMIN = UUID.randomUUID();

    private final CustomerCreditAccountRepository accounts = mock(CustomerCreditAccountRepository.class);
    private final PaymentsGateway payments = mock(PaymentsGateway.class);
    private final org.springframework.context.ApplicationEventPublisher events =
            mock(org.springframework.context.ApplicationEventPublisher.class);
    private final AdministerCreditUseCase useCase = new AdministerCreditUseCase(accounts, payments,
            Clock.fixed(NOW, ZoneOffset.UTC), events);

    private CustomerCreditAccount account;

    @BeforeEach
    void setUp() {
        account = CustomerCreditAccount.open(UUID.randomUUID(), CUSTOMER);
        when(accounts.findByCustomerId(CUSTOMER)).thenReturn(Optional.of(account));
    }

    private static Money eur(String amount) {
        return Money.of(new BigDecimal(amount), Currency.EUR);
    }

    private CreditLot refundableLot(Money amount) {
        return account.grant(amount, GrantSource.CANCELLATION_REFUND, "BKG-1", null,
                "GRANT:" + UUID.randomUUID(), NOW, null, "cancelled");
    }

    // ── cash-out verifies the payment refund ─────────────────────────────────────────────────

    @Test
    void aVerifiedPayoutCashesTheLotOut() {
        CreditLot lot = refundableLot(eur("50.00"));
        when(payments.refundFor("payout-7")).thenReturn(Optional.of(
                new PaymentsGateway.Refund("payout-7", eur("50.00"), eur("50.00"), true)));

        Money paid = useCase.cashOut(CUSTOMER, lot.id(), "payout-7", ADMIN, "complaint settled");

        assertThat(paid).isEqualTo(eur("50.00"));
        assertThat(lot.state()).isEqualTo(LotState.REFUNDED_OUT);
        verify(accounts).save(account);
    }

    @Test
    void anInventedPayoutRefIsRefusedAndNothingIsWritten() {
        CreditLot lot = refundableLot(eur("50.00"));
        when(payments.refundFor("invented")).thenReturn(Optional.empty());

        assertThatThrownBy(() -> useCase.cashOut(CUSTOMER, lot.id(), "invented", ADMIN, null))
                .isInstanceOf(CreditException.PayoutNotVerified.class)
                .hasMessageContaining("Make the payment refund first");

        assertThat(lot.state()).isEqualTo(LotState.OPEN);
        verify(accounts, never()).save(any());
    }

    @Test
    void aPayoutWhoseAmountDisagreesWithTheLotIsRefused() {
        CreditLot lot = refundableLot(eur("50.00"));
        when(payments.refundFor("payout-7")).thenReturn(Optional.of(
                new PaymentsGateway.Refund("payout-7", eur("30.00"), eur("30.00"), true)));

        assertThatThrownBy(() -> useCase.cashOut(CUSTOMER, lot.id(), "payout-7", ADMIN, null))
                .isInstanceOf(CreditException.PayoutNotVerified.class)
                .hasMessageContaining("30.00");

        assertThat(lot.state()).isEqualTo(LotState.OPEN);
    }

    @Test
    void aCrossCurrencyPayoutIsComparedByItsEurCash() {
        CreditLot lot = refundableLot(eur("50.00"));
        // The charge was in USD; the admin stated the EUR cash that left the bank — it disagrees.
        when(payments.refundFor("payout-7")).thenReturn(Optional.of(new PaymentsGateway.Refund("payout-7",
                Money.of(new BigDecimal("55.00"), Currency.USD), eur("48.00"), true)));

        assertThatThrownBy(() -> useCase.cashOut(CUSTOMER, lot.id(), "payout-7", ADMIN, null))
                .isInstanceOf(CreditException.PayoutNotVerified.class);
    }

    // ── the freeze leaves a record ───────────────────────────────────────────────────────────

    @Test
    void blockingFlipsTheStatusStampsTheMomentAndWritesTheEvent() {
        useCase.block(CUSTOMER, ADMIN, "fraud review");

        assertThat(account.status()).isEqualTo(CustomerCreditAccountStatus.BLOCKED);
        assertThat(account.blockedAt()).isEqualTo(NOW);
        ArgumentCaptor<CreditAccountEvent> event = ArgumentCaptor.forClass(CreditAccountEvent.class);
        verify(accounts).saveEvent(event.capture());
        assertThat(event.getValue()).satisfies(recorded -> {
            assertThat(recorded.kind()).isEqualTo(CreditAccountEvent.Kind.BLOCK);
            assertThat(recorded.accountId()).isEqualTo(account.id());
            assertThat(recorded.actedBy()).isEqualTo(ADMIN);
            assertThat(recorded.reason()).isEqualTo("fraud review");
        });
    }

    @Test
    void blockingTwiceWritesOneEventAndKeepsTheFirstStamp() {
        useCase.block(CUSTOMER, ADMIN, "fraud review");
        useCase.block(CUSTOMER, ADMIN, "double-click");

        verify(accounts).saveEvent(any());   // exactly once
        assertThat(account.blockedAt()).isEqualTo(NOW);
    }

    @Test
    void unblockingWritesTheEventWithWhatTheFreezeCameTo() {
        useCase.block(CUSTOMER, ADMIN, "fraud review");
        useCase.unblock(CUSTOMER, ADMIN, "cleared");

        assertThat(account.status()).isEqualTo(CustomerCreditAccountStatus.USABLE);
        ArgumentCaptor<CreditAccountEvent> events = ArgumentCaptor.forClass(CreditAccountEvent.class);
        verify(accounts, org.mockito.Mockito.times(2)).saveEvent(events.capture());
        CreditAccountEvent unblock = events.getAllValues().get(1);
        assertThat(unblock.kind()).isEqualTo(CreditAccountEvent.Kind.UNBLOCK);
        assertThat(unblock.reason()).contains("cleared").contains("frozen 0 day(s)");
    }

    @Test
    void unblockingAUsableAccountWritesNothing() {
        useCase.unblock(CUSTOMER, ADMIN, "nothing to lift");

        verify(accounts, never()).saveEvent(any());
        verify(accounts, never()).save(any());
    }
}
