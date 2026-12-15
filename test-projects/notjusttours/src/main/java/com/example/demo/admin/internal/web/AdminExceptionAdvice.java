package com.example.demo.admin.internal.web;

import com.example.demo.admin.internal.domain.admin.AdminException;
import com.example.demo.shared.web.ApiProblem;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.http.ResponseEntity;
import org.springframework.orm.ObjectOptimisticLockingFailureException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

/**
 * Maps the admin module's typed failures to HTTP: an unknown administrator or user → {@code 404}; a change the
 * current state refuses (already an admin, revoked, the address has an account, the last manager, revoking oneself)
 * → {@code 409}; an account that cannot be promoted because of its role → {@code 422}. A {@code 403} never comes
 * from here — the security path rule answers before the controller for anyone without {@code MANAGE_ADMINS}.
 * The problem code is the failure's simple class name, so the console can branch on it. Scoped to this module's
 * web package and ordered ahead of the shared catch-all.
 */
@Order(Ordered.HIGHEST_PRECEDENCE)
@RestControllerAdvice(basePackages = "com.example.demo.admin.internal.web")
class AdminExceptionAdvice {

    /**
     * The sealed interface itself is not a {@code Throwable}, so the handler names every variant — the compiler
     * keeps the {@code switch} below exhaustive, so a new variant cannot be added without being mapped, and this
     * list is the one place to remember to register it.
     */
    @ExceptionHandler({
            AdminException.AdminNotFound.class, AdminException.UserNotFound.class, AdminException.NotACustomer.class,
            AdminException.AlreadyAdmin.class, AdminException.AdminRevoked.class,
            AdminException.EmailAlreadyRegistered.class, AdminException.CannotRevokeSelf.class,
            AdminException.LastManagingAdmin.class})
    ResponseEntity<ProblemDetail> onAdminError(RuntimeException ex) {
        AdminException failure = (AdminException) ex;
        HttpStatus status = switch (failure) {
            case AdminException.AdminNotFound ignored -> HttpStatus.NOT_FOUND;
            case AdminException.UserNotFound ignored -> HttpStatus.NOT_FOUND;
            case AdminException.NotACustomer ignored -> HttpStatus.UNPROCESSABLE_ENTITY;
            case AdminException.AlreadyAdmin ignored -> HttpStatus.CONFLICT;
            case AdminException.AdminRevoked ignored -> HttpStatus.CONFLICT;
            case AdminException.EmailAlreadyRegistered ignored -> HttpStatus.CONFLICT;
            case AdminException.CannotRevokeSelf ignored -> HttpStatus.CONFLICT;
            case AdminException.LastManagingAdmin ignored -> HttpStatus.CONFLICT;
        };
        return ApiProblem.response(status, ex);
    }

    /** Two admins edited the same colleague at once: the loser reloads and applies the change again. */
    @ExceptionHandler(ObjectOptimisticLockingFailureException.class)
    ResponseEntity<ProblemDetail> onConcurrentEdit(ObjectOptimisticLockingFailureException ex) {
        return ApiProblem.response(HttpStatus.CONFLICT, "CONCURRENT_EDIT",
                "Someone else changed this administrator while you were editing — reload and try again.");
    }
}
