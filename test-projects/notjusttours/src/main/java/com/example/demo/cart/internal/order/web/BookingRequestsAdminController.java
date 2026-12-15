package com.example.demo.cart.internal.order.web;

import com.example.demo.cart.internal.cart.domain.ExcursionCartItem;
import com.example.demo.cart.internal.order.application.AnswerBookingRequestUseCase;
import com.example.demo.cart.internal.order.domain.Order;
import com.example.demo.cart.internal.order.domain.OrderException;
import com.example.demo.cart.internal.order.domain.OrderRepository;
import com.example.demo.security.CurrentUser;
import com.example.demo.security.UserRole;
import com.example.demo.shared.web.ApiProblem;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.http.ResponseEntity;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * Admin booking-request surface ({@code /api/admin/booking-requests}; ROLE_ADMIN) — the v1
 * <strong>admin-mediated</strong> answer channel (docs/features/on-request-booking.md §6.6): the supplier
 * participates by email and ops enters accept / decline here, exactly how supplier status is entered in
 * fulfilment today. The v2 supplier portal adds its own controller in front of the same use case.
 */
@RestController
@RequestMapping("/api/admin/booking-requests")
class BookingRequestsAdminController {

    private final OrderRepository orders;
    private final AnswerBookingRequestUseCase answer;

    BookingRequestsAdminController(OrderRepository orders, AnswerBookingRequestUseCase answer) {
        this.orders = orders;
        this.answer = answer;
    }

    /** Every order that reached the request branch, unanswered first then newest first. */
    @GetMapping
    @Transactional(readOnly = true)
    List<BookingRequestView> list() {
        return orders.findBookingRequests().stream().map(BookingRequestsAdminController::toView).toList();
    }

    /** One request in full — the detail page's read. 404 for an unknown id or an order off the request branch. */
    @GetMapping("/{orderId}")
    @Transactional(readOnly = true)
    ResponseEntity<BookingRequestView> get(@PathVariable UUID orderId) {
        return orders.findById(orderId)
                .filter(order -> order.confirmationRequired() && order.requestedAt() != null)
                .map(order -> ResponseEntity.ok(toView(order)))
                .orElseGet(() -> ResponseEntity.notFound().build());
    }

    /**
     * Record the supplier's yes — opens the customer's pay window and sends the pay-now mail.
     * {@code payWindowHours} is the deadline the admin grants for the payment (falls back to the configured
     * default when absent); past it the sweep expires the order automatically.
     */
    @PostMapping("/{orderId}/accept")
    ResponseEntity<Void> accept(@CurrentUser UserRole actor, @PathVariable UUID orderId,
            @RequestBody(required = false) AnswerRequest request) {
        answer.accept(orderId,
                request == null ? null : request.payWindowHours(),
                request == null ? null : request.note(),
                adminEmail(actor));
        return ResponseEntity.noContent().build();
    }

    /** Record the supplier's no — terminal; the note travels into the customer's apology mail. */
    @PostMapping("/{orderId}/decline")
    ResponseEntity<Void> decline(@CurrentUser UserRole actor, @PathVariable UUID orderId,
            @RequestBody(required = false) AnswerRequest request) {
        answer.decline(orderId, request == null ? null : request.note(), adminEmail(actor));
        return ResponseEntity.noContent().build();
    }

    private static String adminEmail(UserRole actor) {
        return actor instanceof UserRole.AdminRole admin ? admin.email() : null;
    }

    private static BookingRequestView toView(Order order) {
        List<RequestLineView> lines = order.items().stream()
                .filter(ExcursionCartItem.class::isInstance)
                .map(ExcursionCartItem.class::cast)
                .map(BookingRequestsAdminController::toLine)
                .toList();
        return new BookingRequestView(order.id(), order.reference(), order.status().name(), order.ownerId(),
                order.requestedAt(), order.answerUntil(), order.confirmedUntil(), order.answeredAt(),
                order.answeredBy(), order.answerNote(), lines);
    }

    private static RequestLineView toLine(ExcursionCartItem item) {
        return new RequestLineView(item.id(), item.getExcursion().excursionId(), item.getExcursion().slug(),
                item.getDeparture().date(), item.getDeparture().timeSlot(),
                item.getParty().adults(), item.getParty().children(),
                item.getBreakdown().grandTotal().amount(), item.getBreakdown().grandTotal().currency().name(),
                item.getPickupSnapshot() == null ? null
                        : item.getPickupSnapshot().name() == null ? null
                                : item.getPickupSnapshot().name().get(com.example.demo.language.Language.ENGLISH),
                fieldAnswers(item));
    }

    /**
     * The traveller's booking-field answers, flattened for the ops eye: the English label plus every filled
     * value (a per-participant field contributes one value per traveller). Empty when the excursion collects
     * no fields, or nothing is filled yet.
     */
    private static List<FieldAnswerView> fieldAnswers(ExcursionCartItem item) {
        com.example.demo.cart.BookingFields fields = item.getBookingFields();
        if (fields == null) {
            return List.of();
        }
        return fields.fields().stream()
                .map(field -> new FieldAnswerView(
                        field.label() == null ? field.code()
                                : field.label().get(com.example.demo.language.Language.ENGLISH),
                        field.answers().stream()
                                .map(answer -> answer.value())
                                .filter(value -> value != null && !value.isBlank())
                                .toList()))
                .filter(view -> !view.values().isEmpty())
                .toList();
    }

    @ExceptionHandler(OrderException.class)
    ResponseEntity<ProblemDetail> onOrderException(OrderException ex) {
        HttpStatus status = switch (ex) {
            case OrderException.NotFound ignored -> HttpStatus.NOT_FOUND;
            case OrderException.NotEditable ignored -> HttpStatus.CONFLICT;
            default -> HttpStatus.UNPROCESSABLE_ENTITY;
        };
        return ApiProblem.response(status, "BOOKING_REQUEST_" + status.name(), ex.getMessage());
    }

    /** {@code payWindowHours} matters only on accept — the payment deadline the admin grants (null = default). */
    record AnswerRequest(String note, Integer payWindowHours) {
    }

    record BookingRequestView(UUID orderId, String reference, String status, UUID customerId,
            Instant requestedAt, Instant answerUntil, Instant confirmedUntil, Instant answeredAt,
            String answeredBy, String answerNote, List<RequestLineView> lines) {
    }

    record RequestLineView(UUID itemId, UUID excursionId, String excursionSlug, LocalDate date, String timeSlot,
            int adults, List<Integer> childAges, BigDecimal total, String currency, String pickupName,
            List<FieldAnswerView> fieldAnswers) {
    }

    /** One booking field's filled answers — the English label and every value the traveller entered. */
    record FieldAnswerView(String label, List<String> values) {
    }
}
