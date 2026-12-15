package com.example.demo.cart.internal.cart.application;

import com.example.demo.cart.BookingFields;
import com.example.demo.cart.internal.cart.domain.Cart;
import com.example.demo.cart.internal.cart.domain.CartException;
import com.example.demo.cart.internal.cart.domain.CartItem;
import com.example.demo.cart.internal.cart.domain.CartRepository;
import com.example.demo.cart.internal.shared.OwnerType;
import com.example.demo.shared.annotations.UseCase;
import com.example.demo.shared.domain.Result;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;
import org.springframework.transaction.annotation.Transactional;

/**
 * Fills excursion cart items' booking fields with the customer's answers — the write counterpart to
 * {@link AddCartItemUseCase}. Loads the owner's cart (so an item is only fillable by its own owner), applies the
 * answers to the matching field/participant slots and re-derives each item's completeness flag. Invalid values are
 * <strong>accepted</strong> (they simply leave that field {@code valid = false} for the customer to correct) — only a
 * missing item is a failure.
 *
 * <p>{@link #execute} fills a single item; {@link #fillMany} fills several in one pass (one cart load, one save).
 * The batch is <strong>all-or-nothing</strong>: every referenced item id is checked before any is mutated, so a
 * single unknown id fails the whole request without partially applying the rest. Returns the updated {@link Cart}.
 */
@UseCase
@Transactional
public class FillBookingFieldsUseCase {

    private final CartRepository cartRepository;

    FillBookingFieldsUseCase(CartRepository cartRepository) {
        this.cartRepository = cartRepository;
    }

    /** Apply {@code command}'s answers to the owner's item; a {@link CartException.ItemNotFound} when it is not in the cart. */
    public Result<Cart, CartException> execute(Command command) {
        return fill(command.userId(), command.ownerType(),
                List.of(new ItemAnswers(command.itemId(), command.answers())));
    }

    /** Apply answers to several of the owner's items at once; fails (mutating nothing) if any item id is unknown. */
    public Result<Cart, CartException> fillMany(BatchCommand command) {
        return fill(command.userId(), command.ownerType(), command.items());
    }

    private Result<Cart, CartException> fill(UUID userId, OwnerType ownerType, List<ItemAnswers> items) {
        Cart cart = cartRepository.getByUserIdAndType(userId, ownerType);
        // Every cart item can carry booking fields now (excursion + transfer); fillBookingFields is a no-op on
        // a kind without fields, so no per-type filter is needed.
        Map<UUID, CartItem> byId = cart.items().stream()
                .collect(Collectors.toMap(CartItem::id, Function.identity()));

        // Validate every referenced item is in the cart before mutating any (all-or-nothing).
        for (ItemAnswers item : items) {
            if (!byId.containsKey(item.itemId())) {
                return Result.failure(new CartException.ItemNotFound(item.itemId()));
            }
        }
        for (ItemAnswers item : items) {
            byId.get(item.itemId()).fillBookingFields(item.answers());
        }
        cartRepository.save(cart);
        return Result.success(cart);
    }

    /** Which item to fill (for a given owner) and the answers to apply. */
    public record Command(UUID userId, OwnerType ownerType, UUID itemId, List<BookingFields.AnswerInput> answers) {

        public Command {
            Objects.requireNonNull(userId, "userId must not be null");
            Objects.requireNonNull(ownerType, "ownerType must not be null");
            Objects.requireNonNull(itemId, "itemId must not be null");
            answers = answers == null ? List.of() : List.copyOf(answers);
        }
    }

    /** Fill several of the owner's items in one pass. */
    public record BatchCommand(UUID userId, OwnerType ownerType, List<ItemAnswers> items) {

        public BatchCommand {
            Objects.requireNonNull(userId, "userId must not be null");
            Objects.requireNonNull(ownerType, "ownerType must not be null");
            items = items == null ? List.of() : List.copyOf(items);
        }
    }

    /** One item's answers within a batch. */
    public record ItemAnswers(UUID itemId, List<BookingFields.AnswerInput> answers) {

        public ItemAnswers {
            Objects.requireNonNull(itemId, "itemId must not be null");
            answers = answers == null ? List.of() : List.copyOf(answers);
        }
    }
}
