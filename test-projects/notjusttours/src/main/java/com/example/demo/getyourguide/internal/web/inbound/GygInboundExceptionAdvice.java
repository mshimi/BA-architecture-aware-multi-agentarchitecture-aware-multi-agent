package com.example.demo.getyourguide.internal.web.inbound;

import com.example.demo.getyourguide.internal.web.inbound.response.GygErrorCode;
import com.example.demo.getyourguide.internal.web.inbound.response.GygResponse;
import jakarta.validation.ConstraintViolationException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.MissingServletRequestParameterException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.method.annotation.HandlerMethodValidationException;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;

/**
 * Turns whatever the inbound controllers throw into GetYourGuide's answer — HTTP 200 with an
 * {@code errorCode} — and nothing else. Scoped to this package, so the platform's {@code ProblemDetail}
 * advice never touches these responses. The contract's own error codes are answered directly by the
 * controllers; what lands here is only the request itself being wrong ({@code VALIDATION_FAILURE}) or a
 * genuine surprise ({@code INTERNAL_SYSTEM_FAILURE} — the code that makes GetYourGuide retry a booking, so
 * it must never be returned for a request that was merely invalid).
 */
@Order(Ordered.HIGHEST_PRECEDENCE)
@RestControllerAdvice(basePackageClasses = GygInboundExceptionAdvice.class)
class GygInboundExceptionAdvice {

    private static final Logger log = LoggerFactory.getLogger(GygInboundExceptionAdvice.class);

    @ExceptionHandler({MethodArgumentNotValidException.class, HttpMessageNotReadableException.class,
            MissingServletRequestParameterException.class, MethodArgumentTypeMismatchException.class,
            ConstraintViolationException.class, HandlerMethodValidationException.class,
            IllegalArgumentException.class})
    GygResponse validationFailure(Exception ex) {
        return GygResponse.error(GygErrorCode.VALIDATION_FAILURE, firstLine(ex.getMessage()));
    }

    @ExceptionHandler(Exception.class)
    GygResponse internalFailure(Exception ex) {
        log.error("GetYourGuide inbound call failed", ex);
        return GygResponse.error(GygErrorCode.INTERNAL_SYSTEM_FAILURE, "unexpected failure");
    }

    private static String firstLine(String message) {
        if (message == null || message.isBlank()) {
            return "invalid request";
        }
        var newline = message.indexOf('\n');
        return newline < 0 ? message : message.substring(0, newline);
    }
}
