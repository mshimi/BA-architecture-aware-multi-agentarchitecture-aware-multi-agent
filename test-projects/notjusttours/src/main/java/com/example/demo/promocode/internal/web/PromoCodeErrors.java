package com.example.demo.promocode.internal.web;

import com.example.demo.promocode.internal.domain.PromoCodeException;
import com.example.demo.shared.web.ApiProblem;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

/**
 * The one exhaustive {@link PromoCodeException} → HTTP mapping for the whole module. Status conventions:
 * 404 {@code *NotFound}, 409 duplicates / already-in-that-state, 422 writes against a deactivated
 * target, 400 invalid input.
 *
 * <p>Now a module advice rather than a static helper the three admin controllers each declared a handler to
 * delegate to (CC-2) — the switch was already in one place, but the plumbing around it was not.
 */
// ahead of shared/web ApiErrorAdvice: its catch-all would otherwise win this module's failures
@Order(Ordered.HIGHEST_PRECEDENCE)
@RestControllerAdvice(basePackages = "com.example.demo.promocode.internal.web")
class PromoCodeErrors {
    @ExceptionHandler(PromoCodeException.class)
    ResponseEntity<ProblemDetail> onPromoCodeException(PromoCodeException ex) {
        HttpStatus status;
        String code;
        switch (ex) {
            case PromoCodeException.CodeNotFound ignored -> {
                status = HttpStatus.NOT_FOUND;
                code = "PROMO_CODE_NOT_FOUND";
            }
            case PromoCodeException.AgencyNotFound ignored -> {
                status = HttpStatus.NOT_FOUND;
                code = "AGENCY_NOT_FOUND";
            }
            case PromoCodeException.PartnerNotFound ignored -> {
                status = HttpStatus.NOT_FOUND;
                code = "PARTNER_NOT_FOUND";
            }
            case PromoCodeException.SupplierNotFound ignored -> {
                status = HttpStatus.NOT_FOUND;
                code = "SUPPLIER_NOT_FOUND";
            }
            case PromoCodeException.DuplicateCode ignored -> {
                status = HttpStatus.CONFLICT;
                code = "DUPLICATE_CODE";
            }
            case PromoCodeException.AlreadyDeactivated ignored -> {
                status = HttpStatus.CONFLICT;
                code = "ALREADY_DEACTIVATED";
            }
            case PromoCodeException.AgencyDeactivated ignored -> {
                status = HttpStatus.UNPROCESSABLE_ENTITY;
                code = "AGENCY_DEACTIVATED";
            }
            case PromoCodeException.PartnerDeactivated ignored -> {
                status = HttpStatus.UNPROCESSABLE_ENTITY;
                code = "PARTNER_DEACTIVATED";
            }
            case PromoCodeException.InvalidPercentage ignored -> {
                status = HttpStatus.BAD_REQUEST;
                code = "INVALID_PERCENTAGE";
            }
            case PromoCodeException.InvalidWindow ignored -> {
                status = HttpStatus.BAD_REQUEST;
                code = "INVALID_WINDOW";
            }
            case PromoCodeException.InvalidMaxRedemptions ignored -> {
                status = HttpStatus.BAD_REQUEST;
                code = "INVALID_MAX_REDEMPTIONS";
            }
            case PromoCodeException.InvalidCode ignored -> {
                status = HttpStatus.BAD_REQUEST;
                code = "INVALID_CODE";
            }
            case PromoCodeException.InvalidBatchSize ignored -> {
                status = HttpStatus.BAD_REQUEST;
                code = "INVALID_BATCH_SIZE";
            }
            case PromoCodeException.MissingPartner ignored -> {
                status = HttpStatus.BAD_REQUEST;
                code = "MISSING_PARTNER";
            }
        }
        return ApiProblem.response(status, code, ex.getMessage());
    }
}
