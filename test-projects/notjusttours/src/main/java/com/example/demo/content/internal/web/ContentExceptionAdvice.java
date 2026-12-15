package com.example.demo.content.internal.web;

import com.example.demo.content.internal.domain.pages.InvalidPageSectionsException;
import com.example.demo.content.internal.domain.pages.UnknownPageException;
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
 * What a refused content edit looks like over HTTP. An unregistered page key → {@code 404}; a structurally invalid
 * section list or an unaddressable image slot → {@code 400} <em>keeping the thrown message</em>, because "two sections
 * share the key 'hero'" tells the admin what to fix and a bare 400 sends them to a developer; a lost optimistic-lock
 * race → {@code 409}, which the aggregate's {@code @Version} has always detected but nothing translated, so the losing
 * admin used to get a bodiless 500 and no hint that their edit was gone.
 */
// ahead of shared/web ApiErrorAdvice: its catch-all would otherwise win this module's failures
@Order(Ordered.HIGHEST_PRECEDENCE)
@RestControllerAdvice(basePackages = "com.example.demo.content.internal.web")
class ContentExceptionAdvice {

    @ExceptionHandler(UnknownPageException.class)
    ResponseEntity<ProblemDetail> onUnknownPage(UnknownPageException ex) {
        return ApiProblem.response(HttpStatus.NOT_FOUND, "PAGE_NOT_FOUND", ex.getMessage());
    }

    @ExceptionHandler(InvalidPageSectionsException.class)
    ResponseEntity<ProblemDetail> onInvalidSections(InvalidPageSectionsException ex) {
        return ApiProblem.response(HttpStatus.BAD_REQUEST, "INVALID_PAGE_SECTIONS", ex.getMessage());
    }

    /**
     * The image-slot editor navigates a slash path through the page's JSON by hand and refuses precisely — "no section
     * 'hero' on this page", "expected a list index but got 'first'". Those messages are the whole diagnostic, so they
     * are passed through rather than flattened into a generic 400.
     */
    @ExceptionHandler(IllegalArgumentException.class)
    ResponseEntity<ProblemDetail> onBadArgument(IllegalArgumentException ex) {
        return ApiProblem.response(HttpStatus.BAD_REQUEST, "INVALID_CONTENT_REQUEST", ex.getMessage());
    }

    /**
     * A stale write lost the optimistic-lock race: someone else saved the page between this admin's load and save.
     * Pages are replaced wholesale, so retrying as-is would silently overwrite the other edit — reload and re-apply.
     */
    @ExceptionHandler(ObjectOptimisticLockingFailureException.class)
    ResponseEntity<ProblemDetail> onConcurrentEdit(ObjectOptimisticLockingFailureException ex) {
        return ApiProblem.response(HttpStatus.CONFLICT, "PAGE_VERSION_CONFLICT",
                "Someone else saved this page while you were editing — reload and apply your change again.");
    }
}
