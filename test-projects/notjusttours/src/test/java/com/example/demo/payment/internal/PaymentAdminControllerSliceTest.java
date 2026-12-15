package com.example.demo.payment.internal;

import com.example.demo.shared.web.WebSliceTest;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.example.demo.payment.PaymentGateway;
import com.example.demo.shared.domain.Result;
import com.example.demo.shared.domain.money.Currency;
import com.example.demo.shared.domain.money.Money;
import java.math.BigDecimal;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

/**
 * The HTTP contract of the refund command — a {@code @WebMvcTest} SLICE, not a {@code @SpringBootTest}:
 * only this controller and MockMvc are on the context, collaborators are {@code @MockitoBean}s, and no
 * datasource (so no Docker) is involved. This class is the template CC-7 asks for — the suite is 69
 * {@code @SpringBootTest}s and this is the first controller test that runs anywhere.
 *
 * <p>Security filters are off ({@code addFilters = false}): the admin path rule is the security module's
 * global contract, exercised by its own integration tests — what belongs HERE is this controller's
 * translation of commands to gateway calls and failures to statuses.
 */
@WebSliceTest(PaymentAdminController.class)
class PaymentAdminControllerSliceTest {

    @Autowired
    private MockMvc mvc;

    @MockitoBean
    private PaymentGateway payments;

    private static final String BODY = """
            {
              "sessionId": "cs_123",
              "bookingReference": "BKG-EX0001",
              "amount": 30.00,
              "currency": "EUR",
              "actualEur": 30.00,
              "refundRef": "complaint-1",
              "reason": "late pickup"
            }""";

    @Test
    void aRefundCommandReachesTheGatewayIntactAndAnswersWithTheProviderConfirmation() throws Exception {
        when(payments.refund(any())).thenReturn(Result.success(new PaymentGateway.RefundResult(
                "re_123", Money.of(new BigDecimal("30.00"), Currency.EUR))));

        mvc.perform(post("/api/admin/payments/refunds").contentType(MediaType.APPLICATION_JSON).content(BODY))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.providerRefundId").value("re_123"))
                .andExpect(jsonPath("$.amount").value(30.00))
                .andExpect(jsonPath("$.currency").value("EUR"));

        ArgumentCaptor<PaymentGateway.RefundRequest> sent =
                ArgumentCaptor.forClass(PaymentGateway.RefundRequest.class);
        verify(payments).refund(sent.capture());
        org.assertj.core.api.Assertions.assertThat(sent.getValue()).satisfies(request -> {
            org.assertj.core.api.Assertions.assertThat(request.sessionId()).isEqualTo("cs_123");
            org.assertj.core.api.Assertions.assertThat(request.bookingReference()).isEqualTo("BKG-EX0001");
            org.assertj.core.api.Assertions.assertThat(request.refundRef()).isEqualTo("complaint-1");
            org.assertj.core.api.Assertions.assertThat(request.amount())
                    .isEqualTo(Money.of(new BigDecimal("30.00"), Currency.EUR));
        });
    }

    @Test
    void notRefundableIsAConflictNotAServerError() throws Exception {
        when(payments.refund(any()))
                .thenReturn(Result.failure(PaymentGateway.RefundFailure.NOT_REFUNDABLE));

        mvc.perform(post("/api/admin/payments/refunds").contentType(MediaType.APPLICATION_JSON).content(BODY))
                .andExpect(status().isConflict());
    }

    @Test
    void anInvalidAmountIsUnprocessable() throws Exception {
        when(payments.refund(any()))
                .thenReturn(Result.failure(PaymentGateway.RefundFailure.INVALID_AMOUNT));

        mvc.perform(post("/api/admin/payments/refunds").contentType(MediaType.APPLICATION_JSON).content(BODY))
                .andExpect(status().isUnprocessableEntity());
    }

    @Test
    void aGatewayErrorIsABadGateway() throws Exception {
        when(payments.refund(any()))
                .thenReturn(Result.failure(PaymentGateway.RefundFailure.GATEWAY_ERROR));

        mvc.perform(post("/api/admin/payments/refunds").contentType(MediaType.APPLICATION_JSON).content(BODY))
                .andExpect(status().isBadGateway());
    }

    @Test
    void aCommandMissingItsRefundRefIsRejectedBeforeAnyMoneyMoves() throws Exception {
        String noRef = BODY.replace("\"refundRef\": \"complaint-1\",\n", "");

        mvc.perform(post("/api/admin/payments/refunds").contentType(MediaType.APPLICATION_JSON)
                        .content(noRef.replace("\"refundRef\": \"complaint-1\",", "\"refundRef\": \"\",")))
                .andExpect(status().isBadRequest());

        org.mockito.Mockito.verifyNoInteractions(payments);
    }
}
