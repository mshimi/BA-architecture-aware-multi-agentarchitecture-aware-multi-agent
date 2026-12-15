package com.example.demo.credit.internal.application.impl;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.example.demo.credit.CreditEvent;
import com.example.demo.credit.internal.domain.CreditException;
import com.example.demo.credit.internal.domain.CreditLot;
import com.example.demo.credit.internal.domain.CreditMovement;
import com.example.demo.credit.internal.domain.CustomerCreditAccount;
import com.example.demo.credit.internal.domain.CustomerCreditAccountRepository;
import com.example.demo.credit.internal.domain.GrantSource;
import com.example.demo.credit.internal.domain.LotState;
import com.example.demo.credit.internal.domain.MovementKind;
import com.example.demo.credit.internal.domain.PayoutRequest;
import com.example.demo.credit.internal.domain.PayoutRequestRepository;
import com.example.demo.credit.internal.external.PaymentsGateway;
import com.example.demo.shared.domain.money.Currency;
import com.example.demo.shared.domain.money.Money;
import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.context.ApplicationEventPublisher;

/**
 * The payout-request flow against the real aggregate: asking HOLDS the exact amount on refundable lots
 * (goodwill never counts, exact-or-refuse), approving settles as {@code REFUND_OUT} against a VERIFIED
 * refund, rejecting/withdrawing releases — and the money is invisible to the balance the whole way through.
 */
class PayoutRequestsUseCaseTest {

    private static final Instant NOW = Instant.parse("2026-09-01T10:00:00Z");
    private static final UUID CUSTOMER = UUID.randomUUID();
    private static final UUID ADMIN = UUID.randomUUID();

    private final PayoutRequestRepository requests = mock(PayoutRequestRepository.class);
    private final CustomerCreditAccountRepository accounts = mock(CustomerCreditAccountRepository.class);
    private final PaymentsGateway payments = mock(PaymentsGateway.class);
    private final ApplicationEventPublisher events = mock(ApplicationEventPublisher.class);
    private final PayoutRequestsUseCase useCase = new PayoutRequestsUseCase(requests, accounts, payments,
            events, Clock.fixed(NOW, ZoneOffset.UTC),
            mock(com.example.demo.shared.idempotency.IdempotencyClaims.class));

    private CustomerCreditAccount account;

    @BeforeEach
    void setUp() {
        account = CustomerCreditAccount.open(UUID.randomUUID(), CUSTOMER);
        when(accounts.findByCustomerId(CUSTOMER)).thenReturn(Optional.of(account));
        when(requests.save(any())).thenAnswer(invocation -> {
            PayoutRequest saved = invocation.getArgument(0);
            when(requests.findById(saved.id())).thenReturn(Optional.of(saved));
            return saved;
        });
    }

    private static Money eur(String amount) {
        return Money.of(new BigDecimal(amount), Currency.EUR);
    }

    private CreditLot refundable(String amount) {
        return account.grant(eur(amount), GrantSource.CANCELLATION_REFUND, "BKG-1", null,
                "GRANT:" + UUID.randomUUID(), NOW, null, "test refund");
    }

    /** Open a request and wire the standing-hold read the way the adapter would answer it. */
    private PayoutRequest opened(String amount) {
        PayoutRequest request = useCase.request(CUSTOMER, eur(amount), "IBAN DE89 3704 0044 0532 0130 00", "key-1");
        List<CreditMovement> holds = account.drainPendingMovements().stream()
                .filter(m -> m.kind() == MovementKind.HOLD && request.id().equals(m.claimId()))
                .toList();
        when(accounts.standingHoldFor(request.id())).thenReturn(holds);
        return request;
    }

    @Test
    void askingHoldsTheExactAmountAndAnnouncesTheDesk() {
        CreditLot lot = refundable("80.00");

        PayoutRequest request = opened("50.00");

        assertThat(request.status()).isEqualTo(PayoutRequest.Status.REQUESTED);
        assertThat(lot.held()).isEqualByComparingTo(eur("50.00"));
        assertThat(lot.free()).isEqualByComparingTo(eur("30.00")); // what a checkout could still take
        verify(events).publishEvent(any(CreditEvent.PayoutRequested.class));
    }

    @Test
    void goodwillNeverCountsTowardAPayout() {
        refundable("30.00");
        account.grant(eur("100.00"), GrantSource.GOODWILL, null, NOW.plusSeconds(86_400 * 30L),
                "GRANT:" + UUID.randomUUID(), NOW, null, "apology");

        // 130 on the books, 30 refundable — a 50 ask refuses WHOLE, and no desk row exists.
        assertThatThrownBy(() -> useCase.request(CUSTOMER, eur("50.00"), "IBAN", "key-2"))
                .isInstanceOf(CreditException.InsufficientRefundableCredit.class);
        verify(requests, never()).save(any());
    }

    @Test
    void approvingSettlesAgainstAVerifiedRefundAndTheMoneyLeaves() {
        CreditLot lot = refundable("50.00");
        PayoutRequest request = opened("50.00");
        when(payments.refundFor("re_123")).thenReturn(Optional.of(
                new PaymentsGateway.Refund("re_123", eur("50.00"), null, true)));

        useCase.approve(request.id(), "re_123", "paid via stripe", ADMIN);

        assertThat(request.status()).isEqualTo(PayoutRequest.Status.APPROVED);
        assertThat(request.payoutRef()).isEqualTo("re_123");
        assertThat(lot.state()).isEqualTo(LotState.REFUNDED_OUT); // fully consumed — the money LEFT
        List<CreditMovement> settled = account.drainPendingMovements();
        assertThat(settled).singleElement().satisfies(movement -> {
            assertThat(movement.kind()).isEqualTo(MovementKind.REFUND_OUT);
            assertThat(movement.claimId()).isEqualTo(request.id());
        });
    }

    @Test
    void anUnverifiedReferenceRefusesTheApprovalWhole() {
        CreditLot lot = refundable("50.00");
        PayoutRequest request = opened("50.00");
        when(payments.refundFor("invented")).thenReturn(Optional.empty());

        assertThatThrownBy(() -> useCase.approve(request.id(), "invented", null, ADMIN))
                .isInstanceOf(CreditException.PayoutNotVerified.class);

        assertThat(request.status()).isEqualTo(PayoutRequest.Status.REQUESTED); // still deciding
        assertThat(lot.held()).isEqualByComparingTo(eur("50.00"));              // still held
    }

    @Test
    void aDisagreeingAmountRefusesToo() {
        refundable("50.00");
        PayoutRequest request = opened("50.00");
        when(payments.refundFor("re_short")).thenReturn(Optional.of(
                new PaymentsGateway.Refund("re_short", eur("40.00"), null, true)));

        assertThatThrownBy(() -> useCase.approve(request.id(), "re_short", null, ADMIN))
                .isInstanceOf(CreditException.PayoutNotVerified.class);
    }

    @Test
    void rejectingReleasesTheHold() {
        CreditLot lot = refundable("50.00");
        PayoutRequest request = opened("50.00");

        useCase.reject(request.id(), "please contact support first", ADMIN);

        assertThat(request.status()).isEqualTo(PayoutRequest.Status.REJECTED);
        assertThat(request.decisionNote()).isEqualTo("please contact support first");
        assertThat(lot.held()).isEqualByComparingTo(eur("0.00")); // spendable again
        assertThat(lot.state()).isEqualTo(LotState.OPEN);
    }

    @Test
    void withdrawingIsTheCustomersOwnDoorAndForeignAsksReadAsAbsent() {
        CreditLot lot = refundable("50.00");
        PayoutRequest request = opened("50.00");

        assertThatThrownBy(() -> useCase.withdraw(UUID.randomUUID(), request.id()))
                .isInstanceOf(CreditException.PayoutRequestNotFound.class);

        useCase.withdraw(CUSTOMER, request.id());
        assertThat(request.status()).isEqualTo(PayoutRequest.Status.WITHDRAWN);
        assertThat(lot.held()).isEqualByComparingTo(eur("0.00"));
    }

    @Test
    void aPartialLotSplitsAndTheRemainderStaysSpendable() {
        CreditLot lot = refundable("80.00");
        PayoutRequest request = opened("50.00");
        when(payments.refundFor("re_part")).thenReturn(Optional.of(
                new PaymentsGateway.Refund("re_part", eur("50.00"), null, true)));

        useCase.approve(request.id(), "re_part", null, ADMIN);

        // The consumed original is superseded; its 30.00 remainder lives on as an OPEN lot.
        assertThat(lot.state()).isEqualTo(LotState.SUPERSEDED);
        ArgumentCaptor<CustomerCreditAccount> saved = ArgumentCaptor.forClass(CustomerCreditAccount.class);
        verify(accounts, org.mockito.Mockito.atLeastOnce()).save(saved.capture());
        assertThat(saved.getValue().lots())
                .anySatisfy(remainder -> {
                    assertThat(remainder.state()).isEqualTo(LotState.OPEN);
                    assertThat(remainder.amount()).isEqualByComparingTo(eur("30.00"));
                });
    }
}
