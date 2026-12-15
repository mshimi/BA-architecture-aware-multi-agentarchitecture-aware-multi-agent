package com.example.demo.cart.internal.cart.web;

import com.example.demo.cart.internal.cart.application.AddCartItemUseCase;
import com.example.demo.cart.internal.cart.application.FillBookingFieldsUseCase;
import com.example.demo.cart.internal.cart.application.GetCartUseCase;
import com.example.demo.cart.internal.cart.application.RemoveCartItemUseCase;
import com.example.demo.cart.BookingFields;
import com.example.demo.cart.internal.cart.domain.Cart;
import com.example.demo.cart.internal.cart.domain.CartException;
import com.example.demo.cart.internal.shared.OwnerType;
import com.example.demo.cart.internal.cart.web.inputs.AddToCartInput;
import com.example.demo.cart.internal.cart.web.inputs.FillBookingFieldsInput;
import com.example.demo.cart.internal.cart.web.inputs.FillCartBookingFieldsInput;
import com.example.demo.cart.internal.cart.web.views.CartView;
import com.example.demo.security.CurrentUser;
import com.example.demo.security.UserRole;
import com.example.demo.shared.domain.Result;
import com.example.demo.shared.domain.money.Currency;
import com.example.demo.shared.web.SelectedCurrency;
import jakarta.validation.Valid;
import java.util.List;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * Public storefront cart API ({@code /api/cart}) — the guest / customer shopping cart. Each endpoint validates the
 * request and delegates to a cart use case: {@link AddCartItemUseCase} to add, {@link GetCartUseCase} to read,
 * {@link FillBookingFieldsUseCase} to fill an item's booking fields, and {@link RemoveCartItemUseCase} to remove.
 */
@RestController
@RequestMapping("/api/cart")
class CartStorefrontController {

    private static final Logger log = LoggerFactory.getLogger(CartStorefrontController.class);

    private final AddCartItemUseCase addCartItem;
    private final GetCartUseCase getCart;
    private final FillBookingFieldsUseCase fillBookingFields;
    private final RemoveCartItemUseCase removeCartItem;
    private final CartViewAssembler cartViewAssembler;

    CartStorefrontController(AddCartItemUseCase addCartItem, GetCartUseCase getCart,
            FillBookingFieldsUseCase fillBookingFields, RemoveCartItemUseCase removeCartItem,
            CartViewAssembler cartViewAssembler) {
        this.addCartItem = addCartItem;
        this.getCart = getCart;
        this.fillBookingFields = fillBookingFields;
        this.removeCartItem = removeCartItem;
        this.cartViewAssembler = cartViewAssembler;
    }

    /**
     * The current owner's cart, priced in the visitor's {@link SelectedCurrency display currency}: every item's
     * amounts are converted from its own cost currency, with the FX rate surfaced per item.
     */
    @GetMapping("/items")
    CartView getCartItems(@CurrentUser UserRole actor, @SelectedCurrency Currency currency) {
        Owner owner = ownerOf(actor);
        Cart cart = getCart.execute(owner.userId(), owner.ownerType());
        return cartViewAssembler.assemble(cart, currency);
    }

    /**
     * The number of active items in the current owner's cart — a lightweight read for the AppBar cart badge
     * (no pricing / enrichment). Zero when the cart is empty.
     */
    @GetMapping("/count")
    CountResponse getCartCount(@CurrentUser UserRole actor) {
        Owner owner = ownerOf(actor);
        return new CountResponse(getCart.execute(owner.userId(), owner.ownerType()).items().size());
    }

    record CountResponse(int count) {
    }

    /**
     * Add an item to the current owner's cart. On success returns {@code 201 Created} with a minimal
     * {@link AddedItemResponse} — the new item's id and the kind of service it holds. On failure the reason is
     * named rather than discarded: {@code 409 Conflict} for a cart-rule violation (duplicate, cart full, a
     * per-kind limit reached), {@code 422} when the item cannot be priced as asked (W2, {@link CartExceptionAdvice}).
     */
    @PostMapping()
    ResponseEntity<AddedItemResponse> addToCart(@CurrentUser UserRole actor, @Valid @RequestBody AddToCartInput input) {
        Owner owner = ownerOf(actor);
        UUID userId = owner.userId();
        OwnerType ownerType = owner.ownerType();
        log.info("addToCart: user id is {} and role is {}", userId, ownerType);

        String customerName = actor instanceof UserRole.CustomerRole customer ? customer.displayName() : null;
        String customerEmail = actor instanceof UserRole.CustomerRole customer ? customer.email() : null;

        AddCartItemUseCase.Command command = switch (input.serviceType()) {
            case EXCURSION -> {
                AddToCartInput.ExcursionServiceInput excursion = input.excursion();
                yield new AddCartItemUseCase.ExcursionCommand(userId, ownerType, excursion.excursionSlug(),
                        excursion.date(), excursion.timeSlot(), excursion.pickupPlaceId(),
                        input.adults(), input.children(), customerName, customerEmail);
            }
            case TRANSFER -> {
                AddToCartInput.TransferServiceInput transfer = input.transfer();
                List<AddCartItemUseCase.TransferCommand.Way> ways = transfer.ways().stream()
                        .map(way -> new AddCartItemUseCase.TransferCommand.Way(
                                way.tripId(), way.pickupPlaceId(), way.dropoffPlaceId(), way.date(), way.time()))
                        .toList();
                yield new AddCartItemUseCase.TransferCommand(
                        userId, ownerType, input.adults(), input.children(), ways, transfer.extras(),
                        customerName, customerEmail);
            }
        };
        UUID itemId = orThrow(addCartItem.execute(command));
        return ResponseEntity.status(HttpStatus.CREATED).body(new AddedItemResponse(itemId, input.serviceType()));
    }

    /** Minimal confirmation of the item just added to the cart: its id and the kind of service it holds. */
    record AddedItemResponse(UUID itemId, AddToCartInput.ServiceType serviceType) {
    }

    /**
     * Fill an item's booking fields with the customer's answers and return the updated cart (in the display
     * currency). Invalid values are recorded, not rejected — the response marks each field {@code valid} so the
     * form can flag what still needs fixing; the item's {@code bookingFields.complete} says whether it is ready.
     * 404 when the item is not in the caller's cart.
     */
    @PatchMapping("/items/{itemId}/booking-fields")
    ResponseEntity<CartView> fillBookingFields(@CurrentUser UserRole actor, @PathVariable UUID itemId,
            @Valid @RequestBody FillBookingFieldsInput input, @SelectedCurrency Currency currency) {
        Owner owner = ownerOf(actor);
        List<BookingFields.AnswerInput> answers = input.answers().stream()
                .map(answer -> new BookingFields.AnswerInput(
                        answer.fieldId(), answer.participantIndex(), answer.value()))
                .toList();
        Cart cart = orThrow(fillBookingFields.execute(new FillBookingFieldsUseCase.Command(
                owner.userId(), owner.ownerType(), itemId, answers)));
        return ResponseEntity.ok(cartViewAssembler.assemble(cart, currency));
    }

    /**
     * Fill the booking fields of several cart items in one request and return the updated cart (in the display
     * currency). Same recording-not-rejecting semantics as the single-item endpoint; <strong>all-or-nothing</strong>
     * — 404 (applying nothing) when any {@code itemId} in the body is not in the caller's cart.
     */
    @PatchMapping("/booking-fields")
    ResponseEntity<CartView> fillCartBookingFields(@CurrentUser UserRole actor,
            @Valid @RequestBody FillCartBookingFieldsInput input, @SelectedCurrency Currency currency) {
        Owner owner = ownerOf(actor);
        List<FillBookingFieldsUseCase.ItemAnswers> items = input.items().stream()
                .map(item -> new FillBookingFieldsUseCase.ItemAnswers(item.itemId(), item.answers().stream()
                        .map(answer -> new BookingFields.AnswerInput(
                                answer.fieldId(), answer.participantIndex(), answer.value()))
                        .toList()))
                .toList();
        Cart cart = orThrow(fillBookingFields.fillMany(new FillBookingFieldsUseCase.BatchCommand(
                owner.userId(), owner.ownerType(), items)));
        return ResponseEntity.ok(cartViewAssembler.assemble(cart, currency));
    }

    /**
     * Remove an item from the current owner's cart. {@code 204 No Content} once the item is soft-deleted (it leaves
     * the active cart; any order still holding it is invalidated by the removal listener); {@code 404 Not Found} when
     * no such active item belongs to the caller.
     */
    @DeleteMapping("/items/{itemId}")
    ResponseEntity<Void> removeCartItem(@CurrentUser UserRole actor, @PathVariable UUID itemId) {
        Owner owner = ownerOf(actor);
        orThrow(removeCartItem.execute(new RemoveCartItemUseCase.Command(
                owner.userId(), owner.ownerType(), itemId)));
        return ResponseEntity.noContent().build();
    }

    /**
     * The success value, or throw the failure for {@link CartExceptionAdvice} to map. The use case has already
     * committed (or not) by the time it hands back a {@code Result}, so throwing here rolls nothing back — it is
     * only how the sealed failure reaches one exhaustive HTTP mapping instead of four discarded ones (W2).
     */
    private static <T> T orThrow(Result<T, CartException> result) {
        return switch (result) {
            case Result.Success<T, CartException> success -> success.value();
            case Result.Failure<T, CartException> failure -> throw failure.error();
        };
    }

    /**
     * Resolve the acting user to a cart owner. The cart is for guests and customers only — admins / suppliers are
     * already blocked by the security rules, but a defensive {@link AccessDeniedException} guards the mapping.
     */
    private Owner ownerOf(UserRole actor) {
        UUID userId = switch (actor) {
            case UserRole.GuestRole guest -> guest.guestId();
            case UserRole.AuthenticatedRole authenticated -> authenticated.id();
        };
        OwnerType ownerType = switch (actor) {
            case UserRole.GuestRole ignored -> OwnerType.GUEST;
            case UserRole.CustomerRole ignored -> OwnerType.CUSTOMER;
            default -> throw new AccessDeniedException("only guests and customers have a cart");
        };
        return new Owner(userId, ownerType);
    }

    private record Owner(UUID userId, OwnerType ownerType) {
    }
}
