package com.example.demo.cart.internal.cart.web;

import com.example.demo.cart.internal.cart.domain.CartException;
import com.example.demo.shared.web.ApiProblem;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

/**
 * Maps a {@link CartException} to HTTP for the storefront cart endpoints (cart W2). The four mutation endpoints
 * used to discard the failure entirely — every add-to-cart problem collapsed to a bare {@code 409} with no body
 * and every fill / remove problem to a bare {@code 404}, so "the cart is full" and "that excursion cannot be
 * priced for those dates" were indistinguishable to the customer.
 *
 * <p>The sealed hierarchy makes the mapping compiler-checked: an item that is already there or a limit that is
 * reached is a conflict, an item that cannot be priced is unprocessable (the request is well-formed, the
 * offering is not sellable as asked), and an unknown item in the caller's cart is a 404.
 */
// ahead of shared/web ApiErrorAdvice: its catch-all would otherwise win this module's failures
@Order(Ordered.HIGHEST_PRECEDENCE)
@RestControllerAdvice(basePackages = "com.example.demo.cart.internal.cart.web")
class CartExceptionAdvice {

    @ExceptionHandler(CartException.class)
    ResponseEntity<ProblemDetail> onCartException(CartException ex) {
        HttpStatus status = switch (ex) {
            case CartException.ItemNotFound ignored -> HttpStatus.NOT_FOUND;
            case CartException.DuplicateItem ignored -> HttpStatus.CONFLICT;
            case CartException.CartFull ignored -> HttpStatus.CONFLICT;
            case CartException.TooManyExcursions ignored -> HttpStatus.CONFLICT;
            case CartException.TooManyTransfers ignored -> HttpStatus.CONFLICT;
            case CartException.NotPriceable ignored -> HttpStatus.UNPROCESSABLE_ENTITY;
        };
        return ApiProblem.response(status, ex);
    }
}
