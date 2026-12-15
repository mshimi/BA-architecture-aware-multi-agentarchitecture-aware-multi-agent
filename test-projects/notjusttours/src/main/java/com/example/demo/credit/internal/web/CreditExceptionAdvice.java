package com.example.demo.credit.internal.web;

import com.example.demo.credit.internal.domain.CreditException;
import com.example.demo.shared.web.ApiProblem;
import java.util.NoSuchElementException;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

/**
 * What a refused credit operation looks like over HTTP.
 *
 * <p>The distinctions matter to whoever is looking at the screen. "This is a gift and cannot be paid out in
 * cash" is a rule about the money, and an operator who reads it stops asking; a bare 409 sends them to
 * support. So each refusal keeps its own message, and the sealed hierarchy means adding one stops the build
 * here until somebody decides what the caller is told.
 *
 * <p>{@code UNPROCESSABLE_ENTITY} where the request is well-formed but the money will not do what was asked,
 * {@code CONFLICT} where the account has moved on since the caller last looked.
 */
// ahead of shared/web ApiErrorAdvice: its catch-all would otherwise win this module's failures
@Order(Ordered.HIGHEST_PRECEDENCE)
@RestControllerAdvice(basePackages = "com.example.demo.credit.internal.web")
class CreditExceptionAdvice {

    @ExceptionHandler(CreditException.class)
    ResponseEntity<ProblemDetail> onCreditException(CreditException ex) {
        HttpStatus status = switch (ex) {
            case CreditException.InsufficientCredit ignored -> HttpStatus.UNPROCESSABLE_ENTITY;
            case CreditException.NotRefundable ignored -> HttpStatus.UNPROCESSABLE_ENTITY;
            case CreditException.NotExpirable ignored -> HttpStatus.UNPROCESSABLE_ENTITY;
            case CreditException.CurrencyMismatch ignored -> HttpStatus.UNPROCESSABLE_ENTITY;
            case CreditException.LotOverdrawn ignored -> HttpStatus.CONFLICT;
            case CreditException.LotNotOpen ignored -> HttpStatus.CONFLICT;
            case CreditException.AlreadyHeld ignored -> HttpStatus.CONFLICT;
            case CreditException.AccountBlocked ignored -> HttpStatus.CONFLICT;
            case CreditException.PayoutNotVerified ignored -> HttpStatus.UNPROCESSABLE_ENTITY;
            case CreditException.InsufficientRefundableCredit ignored -> HttpStatus.CONFLICT;
            case CreditException.PayoutRequestNotFound ignored -> HttpStatus.NOT_FOUND;
            case CreditException.PayoutRequestNotOpen ignored -> HttpStatus.CONFLICT;
        };
        return ApiProblem.response(status, ex);
    }

    /** A customer with no account at all — nothing to administer, and nothing that could be created here. */
    @ExceptionHandler(NoSuchElementException.class)
    ResponseEntity<ProblemDetail> onMissingAccount(NoSuchElementException ex) {
        return ApiProblem.response(HttpStatus.NOT_FOUND, ex);
    }
}
