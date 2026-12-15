package com.example.demo.security.internal.web;

import com.example.demo.iam.IamException;
import com.example.demo.shared.web.ApiProblem;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;

/**
 * Maps a typed {@link IamException} to its HTTP response — in one place, so every controller that folds an
 * {@code iam} {@link com.example.demo.shared.domain.Result} answers the same status and machine-readable
 * {@code code} for the same failure. Used by {@link AuthController} and {@link ChangePasswordController}.
 *
 * <p>The body is the shared {@link ApiProblem} shape (an RFC 9457 {@code ProblemDetail} carrying {@code code});
 * the {@code code} strings are the ones the storefront / admin already switch on, so they must stay stable.
 * The {@code switch} is exhaustive over the sealed {@link IamException}, so a new variant will not compile
 * until it is mapped here.
 */
final class IamErrors {

    private IamErrors() {
    }

    /** The response for a failed {@code iam} use case. */
    static ResponseEntity<Object> toResponse(IamException error) {
        return switch (error) {
            case IamException.EmailAlreadyRegistered e ->
                    body(HttpStatus.CONFLICT, "EMAIL_ALREADY_REGISTERED", e.getMessage());
            case IamException.InvalidCredentials e ->
                    body(HttpStatus.UNAUTHORIZED, "INVALID_CREDENTIALS", e.getMessage());
            case IamException.AccountInactive e ->
                    body(HttpStatus.FORBIDDEN, "ACCOUNT_INACTIVE", e.getMessage());
            case IamException.EmailNotVerified e ->
                    body(HttpStatus.FORBIDDEN, "EMAIL_NOT_VERIFIED", e.getMessage());
            case IamException.AccountLocked e ->
                    body(HttpStatus.TOO_MANY_REQUESTS, "ACCOUNT_LOCKED", e.getMessage());
            case IamException.UserNotFound e ->
                    body(HttpStatus.NOT_FOUND, "USER_NOT_FOUND", e.getMessage());
            case IamException.InvalidToken e ->
                    body(HttpStatus.BAD_REQUEST, "TOKEN_INVALID", e.getMessage());
            case IamException.NotAPasswordAccount e ->
                    body(HttpStatus.CONFLICT, "NOT_A_PASSWORD_ACCOUNT", e.getMessage());
            case IamException.SupplierNotEligible e ->
                    body(HttpStatus.UNPROCESSABLE_ENTITY, "SUPPLIER_NOT_ELIGIBLE", e.getMessage());
            case IamException.RoleChangeNotAllowed e ->
                    body(HttpStatus.UNPROCESSABLE_ENTITY, "ROLE_CHANGE_NOT_ALLOWED", e.getMessage());
            case IamException.IdentityProviderError e ->
                    body(HttpStatus.BAD_GATEWAY, "IDENTITY_PROVIDER_ERROR", e.getMessage());
            case IamException.IdentityAlreadyLinked e ->
                    body(HttpStatus.CONFLICT, "IDENTITY_ALREADY_LINKED", e.getMessage());
            case IamException.LastSignInMethod e ->
                    body(HttpStatus.CONFLICT, "LAST_SIGN_IN_METHOD", e.getMessage());
        };
    }

    private static ResponseEntity<Object> body(HttpStatus status, String code, String message) {
        return ResponseEntity.status(status).body(ApiProblem.of(status, code, message));
    }
}
