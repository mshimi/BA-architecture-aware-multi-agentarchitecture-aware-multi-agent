package com.example.demo.finance.internal.web;

import com.example.demo.finance.internal.domain.cost.CostException;
import com.example.demo.finance.internal.domain.revenue.PayoutException;
import com.example.demo.finance.internal.domain.supplier.SupplierAdjustmentException;
import com.example.demo.shared.web.ApiProblem;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

/**
 * What a refused payout recording looks like over HTTP. Each refusal keeps its message — "should bring
 * 45.63 EUR but 45.00 was entered" tells the accountant what to check; a bare status code sends them to
 * support. {@code UNPROCESSABLE_ENTITY} where the figures will not do what was asked, {@code CONFLICT}
 * where the books have moved on since the caller last looked, {@code NOT_FOUND} for bookings without
 * revenue.
 */
// ahead of shared/web ApiErrorAdvice: its catch-all would otherwise win this module's failures
@Order(Ordered.HIGHEST_PRECEDENCE)
@RestControllerAdvice(basePackages = "com.example.demo.finance.internal.web")
class FinanceExceptionAdvice {

    @ExceptionHandler(PayoutException.class)
    ResponseEntity<ProblemDetail> onPayoutException(PayoutException ex) {
        HttpStatus status = switch (ex) {
            case PayoutException.DuplicateTransaction ignored -> HttpStatus.CONFLICT;
            case PayoutException.AlreadyCollected ignored -> HttpStatus.CONFLICT;
            case PayoutException.UnknownBookings ignored -> HttpStatus.NOT_FOUND;
            case PayoutException.Unreconcilable ignored -> HttpStatus.UNPROCESSABLE_ENTITY;
            case PayoutException.AmountMismatch ignored -> HttpStatus.UNPROCESSABLE_ENTITY;
            default -> HttpStatus.UNPROCESSABLE_ENTITY;
        };
        return ApiProblem.response(status, ex);
    }

    @ExceptionHandler(CostException.class)
    ResponseEntity<ProblemDetail> onCostException(CostException ex) {
        HttpStatus status = switch (ex) {
            case CostException.DuplicateTransaction ignored -> HttpStatus.CONFLICT;
            case CostException.NotPayable ignored -> HttpStatus.CONFLICT;
            case CostException.NotInPayment ignored -> HttpStatus.CONFLICT;
            case CostException.BookingNotBlockable ignored -> HttpStatus.CONFLICT;
            case CostException.UnknownCosts ignored -> HttpStatus.NOT_FOUND;
            case CostException.MixedSuppliersOrCurrencies ignored -> HttpStatus.UNPROCESSABLE_ENTITY;
            case CostException.AmountMismatch ignored -> HttpStatus.UNPROCESSABLE_ENTITY;
            case CostException.NothingToTransfer ignored -> HttpStatus.UNPROCESSABLE_ENTITY;
            default -> HttpStatus.UNPROCESSABLE_ENTITY;
        };
        return ApiProblem.response(status, ex);
    }

    @ExceptionHandler(SupplierAdjustmentException.class)
    ResponseEntity<ProblemDetail> onAdjustmentException(SupplierAdjustmentException ex) {
        HttpStatus status = switch (ex) {
            case SupplierAdjustmentException.UnknownAdjustments ignored -> HttpStatus.NOT_FOUND;
            case SupplierAdjustmentException.NotOpen ignored -> HttpStatus.CONFLICT;
            default -> HttpStatus.UNPROCESSABLE_ENTITY;
        };
        return ApiProblem.response(status, ex);
    }
}
