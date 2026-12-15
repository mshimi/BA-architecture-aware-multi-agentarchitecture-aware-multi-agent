package com.example.demo.cart.internal.order.web;

import com.example.demo.cart.BookingFields;
import com.example.demo.cart.internal.cart.web.inputs.FillBookingFieldsInput;
import com.example.demo.cart.internal.order.application.ApplyPromoUseCase;
import com.example.demo.cart.internal.order.application.CheckoutCartUseCase;
import com.example.demo.cart.internal.order.application.CancelBookingRequestUseCase;
import com.example.demo.cart.internal.order.application.InitiatePaymentUseCase;
import com.example.demo.cart.internal.order.application.SubmitBookingRequestUseCase;
import com.example.demo.cart.internal.order.application.UpdateOrderUseCase;
import com.example.demo.cart.internal.order.domain.Order;
import com.example.demo.cart.internal.order.domain.OrderException;
import com.example.demo.cart.internal.order.domain.OrderRepository;
import com.example.demo.cart.internal.order.domain.OrderStatus;
import com.example.demo.cart.internal.order.web.views.StorefrontOrderView;
import com.example.demo.security.CurrentUser;
import com.example.demo.security.UserRole;
import com.example.demo.shared.domain.money.Currency;
import com.example.demo.shared.web.ApiProblem;
import com.example.demo.shared.web.SelectedCurrency;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import java.net.URI;
import java.util.List;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * Storefront checkout API ({@code /api/orders}) — customers only (see {@code OrderApiRules}). Phase 1: open a
 * checkout from cart items, read an order (owner-scoped), and list the customer's orders. The promo / currency /
 * booking-field / payment steps are added by later controllers-methods on this class.
 */
@RestController
@RequestMapping("/api/orders")
class OrderStorefrontController {

    private final CheckoutCartUseCase checkout;
    private final ApplyPromoUseCase applyPromo;
    private final UpdateOrderUseCase updateOrder;
    private final InitiatePaymentUseCase initiatePayment;
    private final SubmitBookingRequestUseCase submitBookingRequest;
    private final CancelBookingRequestUseCase cancelBookingRequest;
    private final OrderRepository orders;
    private final OrderViewAssembler views;
    private final java.time.Clock clock;

    OrderStorefrontController(CheckoutCartUseCase checkout, ApplyPromoUseCase applyPromo,
            UpdateOrderUseCase updateOrder, InitiatePaymentUseCase initiatePayment,
            SubmitBookingRequestUseCase submitBookingRequest, CancelBookingRequestUseCase cancelBookingRequest,
            OrderRepository orders, OrderViewAssembler views, java.time.Clock clock) {
        this.clock = clock;
        this.checkout = checkout;
        this.applyPromo = applyPromo;
        this.updateOrder = updateOrder;
        this.initiatePayment = initiatePayment;
        this.submitBookingRequest = submitBookingRequest;
        this.cancelBookingRequest = cancelBookingRequest;
        this.orders = orders;
        this.views = views;
    }

    /**
     * Open a checkout over {@code cartItemIds} (empty = the whole cart), priced in the visitor's display
     * currency. A selection mixing instant and on-request lines opens TWO orders (the partition — see
     * docs/features/on-request-booking.md §5): the response leads with the primary (instant-first) order for
     * backward compatibility and lists every opened order beside it.
     */
    @PostMapping("/checkout")
    ResponseEntity<CheckoutResponse> checkout(@CurrentUser UserRole actor, @RequestBody CheckoutRequest request,
            @SelectedCurrency Currency currency) {
        CheckoutCartUseCase.CheckedOut result = checkout.execute(new CheckoutCartUseCase.Command(
                customerId(actor), request.cartItemIds() == null ? List.of() : request.cartItemIds(), currency));
        CheckoutCartUseCase.CheckedOut.Entry primary = result.primary();
        List<CheckoutOrderEntry> entries = result.orders().stream()
                .map(entry -> new CheckoutOrderEntry(entry.orderId(), entry.reference(), entry.confirmationRequired()))
                .toList();
        return ResponseEntity.created(URI.create("/api/orders/" + primary.orderId()))
                .body(new CheckoutResponse(primary.orderId(), primary.reference(), entries));
    }

    /**
     * Submit an on-request order to the supplier (step 3 of the on-request flow): CHECKOUT →
     * CONFIRMATION_REQUESTED. Gated inside the use case — owner, request-order, complete booking fields,
     * lines still bookable. Returns the updated order view (now carrying the answer deadline).
     */
    @PostMapping("/{id}/request")
    ResponseEntity<StorefrontOrderView> submitRequest(@CurrentUser UserRole actor, @PathVariable UUID id) {
        submitBookingRequest.execute(id, customerId(actor));
        return orderView(id, actor);
    }

    /**
     * Withdraw an on-request order before paying: CONFIRMATION_REQUESTED | CONFIRMED → CANCELLED. Terminal
     * and free — no money ever moved; the supplier is stood down by mail. Returns the updated view so the
     * request detail page can flip to its cancelled state without a second read.
     */
    @PostMapping("/{id}/request/cancel")
    ResponseEntity<StorefrontOrderView> cancelRequest(@CurrentUser UserRole actor, @PathVariable UUID id) {
        cancelBookingRequest.execute(id, customerId(actor));
        return orderView(id, actor);
    }

    /**
     * One order by its human reference (the checkout page's URL key), owner-scoped — a foreign / unknown
     * reference is a 404. A pure read: it used to re-sync a checkout order's currency to the cookie as a
     * side effect (W10), which meant a prefetch or a second tab could silently re-price the order and
     * destroy an applied promo. Re-pricing is now the explicit {@link #changeCurrency PATCH /{id}/currency}.
     */
    @GetMapping("/by-reference/{reference}")
    @Transactional(readOnly = true)
    ResponseEntity<StorefrontOrderView> getByReference(@CurrentUser UserRole actor, @PathVariable String reference) {
        return orders.findByReferenceAndOwner(reference, customerId(actor))
                .map(order -> ResponseEntity.ok(views.assemble(order)))
                .orElseGet(() -> ResponseEntity.notFound().build());
    }

    /** One order by id, owner-scoped — a foreign id is a 404. A pure read, like the by-reference twin. */
    @GetMapping("/{id}")
    @Transactional(readOnly = true)
    ResponseEntity<StorefrontOrderView> get(@CurrentUser UserRole actor, @PathVariable UUID id) {
        return orders.findByIdAndOwner(id, customerId(actor))
                .map(order -> ResponseEntity.ok(views.assemble(order)))
                .orElseGet(() -> ResponseEntity.notFound().build());
    }

    /**
     * Re-price a still-in-checkout order in the visitor's selected display currency (from the cookie, never
     * a request field — the same source the checkout read prices by). The frontend calls this when the
     * AppBar currency and the order's disagree; a GET never does it anymore (W10). Deliberately a mutation,
     * because it IS one: changing currency clears an applied promo (its discount was computed in the old
     * currency), and that must only ever happen on a request the customer caused. A no-op — same currency,
     * or an order past checkout — just answers with the current view.
     */
    @PatchMapping("/{id}/currency")
    ResponseEntity<StorefrontOrderView> changeCurrency(@CurrentUser UserRole actor, @PathVariable UUID id,
            @SelectedCurrency Currency currency) {
        UUID owner = customerId(actor);
        orders.findByIdAndOwner(id, owner)
                .filter(order -> order.status() == OrderStatus.CHECKOUT
                        && order.isValid(clock.instant()) && order.paymentCurrency() != currency)
                .ifPresent(order -> updateOrder.changeCurrency(order.id(), owner, currency));
        return orderView(id, actor);
    }

    /** Apply a promo code (per-line evaluation); 200 with the updated view, or 422 {@code {code}} with the reason. */
    @PostMapping("/{id}/promo")
    ResponseEntity<?> applyPromo(@CurrentUser UserRole actor, @PathVariable UUID id,
            @Valid @RequestBody PromoRequest request) {
        // Owner and customer are the same id on this path — the helper refuses anybody but a CustomerRole — but
        // they are passed separately because they mean different things: one proves the order is yours, the
        // other is what a customer-reserved code is checked against.
        UUID customerId = customerId(actor);
        ApplyPromoUseCase.Result result = applyPromo.execute(id, customerId, request.code(), customerId);
        if (!result.applied()) {
            String reason = result.failure() == null ? "NOT_APPLICABLE" : result.failure().name();
            return ApiProblem.response(HttpStatus.UNPROCESSABLE_ENTITY, reason,
                    "The promo code does not apply to this order.");
        }
        return orderView(id, actor);
    }

    /** Remove any applied promo. */
    @DeleteMapping("/{id}/promo")
    ResponseEntity<StorefrontOrderView> removePromo(@CurrentUser UserRole actor, @PathVariable UUID id) {
        updateOrder.removePromo(id, customerId(actor));
        return orderView(id, actor);
    }

    /** Opt in to applying available store credit at payment. */
    @PostMapping("/{id}/credit")
    ResponseEntity<StorefrontOrderView> enableCredit(@CurrentUser UserRole actor, @PathVariable UUID id) {
        updateOrder.enableCredit(id, customerId(actor));
        return orderView(id, actor);
    }

    /** Opt out of applying store credit. */
    @DeleteMapping("/{id}/credit")
    ResponseEntity<StorefrontOrderView> disableCredit(@CurrentUser UserRole actor, @PathVariable UUID id) {
        updateOrder.disableCredit(id, customerId(actor));
        return orderView(id, actor);
    }

    /** Fill one item's booking fields (step 2) — records answers, returns the updated order. */
    @PatchMapping("/{id}/items/{itemId}/booking-fields")
    ResponseEntity<StorefrontOrderView> fillBookingFields(@CurrentUser UserRole actor, @PathVariable UUID id,
            @PathVariable UUID itemId, @Valid @RequestBody FillBookingFieldsInput input) {
        List<BookingFields.AnswerInput> answers = input.answers().stream()
                .map(answer -> new BookingFields.AnswerInput(answer.fieldId(), answer.participantIndex(), answer.value()))
                .toList();
        updateOrder.fillBookingFields(id, customerId(actor), itemId, answers);
        return orderView(id, actor);
    }

    /** Start payment (step 3): gate + freeze + open a gateway session; returns the client secret for the embed. */
    @PostMapping("/{id}/payment")
    PaymentResponse pay(@CurrentUser UserRole actor, @PathVariable UUID id) {
        InitiatePaymentUseCase.Initiated initiated = initiatePayment.execute(id, customerId(actor), email(actor));
        return new PaymentResponse(initiated.clientSecret());
    }

    /** The order's status — polled by the return page while the webhook is in flight. */
    @GetMapping("/{id}/status")
    @Transactional(readOnly = true)
    ResponseEntity<StatusResponse> status(@CurrentUser UserRole actor, @PathVariable UUID id) {
        return orders.findByIdAndOwner(id, customerId(actor))
                .map(order -> ResponseEntity.ok(new StatusResponse(order.status().name(), order.reference())))
                .orElseGet(() -> ResponseEntity.notFound().build());
    }

    private ResponseEntity<StorefrontOrderView> orderView(UUID id, UserRole actor) {
        // Eager-fetch the items so the (transaction-free) view assembly can read them.
        return orders.findDetailByIdAndOwner(id, customerId(actor))
                .map(views::assemble)
                .map(ResponseEntity::ok)
                .orElseGet(() -> ResponseEntity.notFound().build());
    }

    /** The customer's orders, newest first. */
    @GetMapping
    @Transactional(readOnly = true)
    List<OrderSummary> list(@CurrentUser UserRole actor) {
        return orders.findByOwnerNewestFirst(customerId(actor)).stream()
                .map(order -> new OrderSummary(order.id(), order.reference(), order.status().name(),
                        order.paymentCurrency(), order.chargeTotal(), order.items().size()))
                .toList();
    }

    private static UUID customerId(UserRole actor) {
        if (actor instanceof UserRole.CustomerRole customer) {
            return customer.id();
        }
        throw new AccessDeniedException("only customers have orders");
    }

    private static String email(UserRole actor) {
        return actor instanceof UserRole.CustomerRole customer ? customer.email() : null;
    }

    /** Property naming the unbookable cart lines on an {@code ITEMS_NOT_BOOKABLE} failure. */
    static final String ITEM_IDS = "itemIds";

    @ExceptionHandler(OrderException.class)
    ResponseEntity<ProblemDetail> onOrderException(OrderException ex) {
        HttpStatus status;
        String code;
        switch (ex) {
            case OrderException.NothingToCheckout ignored -> {
                status = HttpStatus.UNPROCESSABLE_ENTITY;
                code = "NOTHING_TO_CHECKOUT";
            }
            case OrderException.ItemsNotBookable ignored -> {
                status = HttpStatus.UNPROCESSABLE_ENTITY;
                code = "ITEMS_NOT_BOOKABLE";
            }
            case OrderException.ExtensionLimitReached ignored -> {
                status = HttpStatus.CONFLICT;
                code = "CHECKOUT_EXTENSION_LIMIT";
            }
            case OrderException.NotFound ignored -> {
                status = HttpStatus.NOT_FOUND;
                code = "ORDER_NOT_FOUND";
            }
            case OrderException.NotEditable ignored -> {
                status = HttpStatus.CONFLICT;
                code = "ORDER_NOT_EDITABLE";
            }
            case OrderException.NotReadyForPayment ignored -> {
                status = HttpStatus.UNPROCESSABLE_ENTITY;
                code = "ORDER_NOT_READY_FOR_PAYMENT";
            }
            case OrderException.RequestNotAllowed ignored -> {
                status = HttpStatus.UNPROCESSABLE_ENTITY;
                code = "REQUEST_NOT_ALLOWED";
            }
        }
        ProblemDetail problem = ApiProblem.of(status, code, ex.getMessage());
        if (ex instanceof OrderException.ItemsNotBookable notBookable) {
            // which lines blocked the checkout, so the cart can flag them; absent (not null) for other failures
            problem.setProperty(ITEM_IDS, notBookable.itemIds());
        }
        return ApiProblem.response(problem);
    }

    record CheckoutRequest(List<UUID> cartItemIds) {
    }

    /** The primary order (backward-compatible lead) plus every opened order — two entries on a mixed cart. */
    record CheckoutResponse(UUID orderId, String reference, List<CheckoutOrderEntry> orders) {
    }

    record CheckoutOrderEntry(UUID orderId, String reference, boolean confirmationRequired) {
    }

    record PromoRequest(@NotBlank String code) {
    }

    record PaymentResponse(String clientSecret) {
    }

    record StatusResponse(String status, String reference) {
    }

    record OrderSummary(UUID id, String reference, String status, Currency paymentCurrency, java.math.BigDecimal chargeTotal,
            int itemCount) {
    }

}
