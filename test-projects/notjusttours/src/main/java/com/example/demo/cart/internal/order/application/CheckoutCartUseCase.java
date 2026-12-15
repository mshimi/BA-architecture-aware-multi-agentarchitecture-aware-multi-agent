package com.example.demo.cart.internal.order.application;

import com.example.demo.cart.internal.cart.domain.CartItem;
import com.example.demo.cart.internal.cart.domain.CartItemRepository;
import com.example.demo.cart.internal.cart.domain.ExcursionCartItem;
import com.example.demo.cart.internal.shared.OwnerType;
import com.example.demo.cart.internal.order.domain.Order;
import com.example.demo.cart.internal.order.domain.OrderException;
import com.example.demo.cart.internal.order.domain.OrderItem;
import com.example.demo.cart.internal.order.domain.OrderRepository;
import com.example.demo.cart.internal.order.domain.OrderStatus;
import com.example.demo.cart.internal.shared.References;
import com.example.demo.cart.internal.external.CatalogGateway;
import com.example.demo.cart.internal.external.PaymentsGateway;
import com.example.demo.shared.annotations.UseCase;
import com.example.demo.shared.domain.money.Currency;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;
import org.springframework.transaction.annotation.Transactional;

/**
 * Opens a checkout {@link Order} over a chosen subset of the (customer) owner's cart items — the Cart → Order
 * step. Enforces the whole-order rules agreed in the checkout design:
 *
 * <ol>
 *   <li><b>Selection</b> — the given item ids (or, when empty, every current cart item) that belong to the owner's
 *       active cart; an empty result is {@link OrderException.NothingToCheckout}.</li>
 *   <li><b>Bookability</b> — every selected item's excursion must still be live; any stale item →
 *       {@link OrderException.ItemsNotBookable} (whole-order: the customer drops it and retries).</li>
 *   <li><b>Extension budget</b> — items currently held by an active order are being re-held; each such item's
 *       {@code extendedCount} is bumped and capped ({@link #MAX_EXTENSIONS}); items held by no active order reset
 *       to 0.</li>
 *   <li><b>Supersede</b> — every active order sharing a selected item is displaced in full (single-holder rule),
 *       and any live payment session it holds is cancelled first. That cancellation happens here, inline: it must
 *       be atomic with the supersede, because a displaced order whose Stripe session stays open can still be paid
 *       from the customer's old tab — money taken for items the new order also charges for.</li>
 *   <li><b>Create</b> — re-hold each item and open a fresh {@code CHECKOUT} order valid for
 *       {@link #VALIDITY_MINUTES}.</li>
 * </ol>
 *
 * <p>Runs in one transaction, and <strong>serializes itself per owner</strong>: the opening read takes a row lock on
 * the owner's active cart items ({@code findAllActiveByOwnerForUpdate}), so two simultaneous submits queue rather
 * than interleave. Without it both requests read "no active holder" before either commits and each opens an order
 * over the same cart-item rows — both payable, for a double charge over one cart. Nothing downstream would catch
 * that: {@code order_items} deliberately has no unique constraint (supersede history needs the duplicates) and
 * {@code CartItem} has no {@code @Version}. The second request then proceeds exactly as a sequential one would,
 * superseding the first order.
 */
@UseCase
public class CheckoutCartUseCase {

    /** The checkout validity window. */
    public static final long VALIDITY_MINUTES = 30;

    /** Hard cap on supersede-and-retry cycles per item. */
    public static final int MAX_EXTENSIONS = 3;

    private final CartItemRepository cartItems;
    private final OrderRepository orders;
    private final CatalogGateway catalog;
    private final PaymentsGateway payments;

    private final java.time.Clock clock;

    CheckoutCartUseCase(CartItemRepository cartItems, OrderRepository orders, CatalogGateway catalog,
            PaymentsGateway payments, java.time.Clock clock) {
        this.cartItems = cartItems;
        this.orders = orders;
        this.catalog = catalog;
        this.payments = payments;
        this.clock = clock;
    }

    @Transactional
    public CheckedOut execute(Command command) {
        // Row-locking read: the serialization point for concurrent checkouts by one owner (A2). Everything below —
        // the holder lookup, the extension budget, the supersede — is check-then-act, and two simultaneous submits
        // would otherwise interleave into two live orders over the same cart rows, both payable.
        List<CartItem> cart = cartItems.findAllActiveByOwnerForUpdate(command.ownerId(), OwnerType.CUSTOMER);
        List<CartItem> selected = select(cart, command.itemIds());
        if (selected.isEmpty()) {
            throw new OrderException.NothingToCheckout();
        }

        List<UUID> stale = selected.stream().filter(this::notBookable).map(CartItem::id).toList();
        if (!stale.isEmpty()) {
            throw new OrderException.ItemsNotBookable(stale);
        }

        List<UUID> selectedIds = selected.stream().map(CartItem::id).toList();
        List<Order> holding = orders.findActiveHoldingAnyOf(command.ownerId(), selectedIds);
        Set<UUID> heldItemIds = holding.stream()
                .flatMap(order -> order.items().stream())
                .map(OrderItem::id)
                .collect(Collectors.toSet());

        // Extension budget: bump held items (cap), reset the rest.
        for (CartItem item : selected) {
            if (heldItemIds.contains(item.id())) {
                if (item.extendedCount() >= MAX_EXTENSIONS) {
                    throw new OrderException.ExtensionLimitReached(MAX_EXTENSIONS);
                }
                item.markExtended();
            } else {
                item.resetExtension();
            }
        }

        // ON-REQUEST partition (docs/features/on-request-booking.md §5): one order can only ever be paid whole
        // (PaymentSettlement splits ONE charge over ALL its lines), so instant and on-request lines can never
        // share an order — a mixed selection opens TWO orders atomically, each holding its own items.
        List<CartItem> instant = selected.stream().filter(item -> !item.onRequest()).toList();
        List<CartItem> onRequest = selected.stream().filter(CartItem::onRequest).toList();
        List<Order> created = new ArrayList<>();
        if (!instant.isEmpty()) {
            created.add(openOrder(command, instant, false));
        }
        if (!onRequest.isEmpty()) {
            created.add(openOrder(command, onRequest, true));
        }

        // Supersede every active order that shared a selected item (whole order), cancelling any live payment
        // session it holds first — same order of operations as ExpireStaleOrdersJob and OrderCartRemovalListener.
        // With a split, the displaced order points at whichever new order took one of its items.
        for (Order order : holding) {
            if (order.status() == OrderStatus.AWAITING_PAYMENT && order.paymentIntentRef() != null) {
                payments.cancelSession(order.paymentIntentRef());
            }
            order.supersede(takerOf(order, created).id());
            orders.save(order);
        }

        cartItems.saveAll(selected); // persist re-hold + extension counters
        List<CheckedOut.Entry> entries = created.stream()
                .map(orders::save)
                .map(order -> new CheckedOut.Entry(order.id(), order.reference(), order.confirmationRequired()))
                .toList();
        return new CheckedOut(entries);
    }

    /** The new order that took one of {@code displaced}'s items (there is always one — that is why it is displaced). */
    private static Order takerOf(Order displaced, List<Order> created) {
        Set<UUID> displacedItemIds = displaced.items().stream().map(OrderItem::id).collect(Collectors.toSet());
        return created.stream()
                .filter(order -> order.items().stream().map(OrderItem::id).anyMatch(displacedItemIds::contains))
                .findFirst()
                .orElse(created.get(0));
    }

    private Order openOrder(Command command, List<CartItem> selected, boolean confirmationRequired) {
        java.time.Instant now = clock.instant();
        selected.forEach(item -> item.renewHold(VALIDITY_MINUTES, now));
        List<OrderItem> lines = selected.stream().map(item -> (OrderItem) item).toList();
        return Order.create(freshReference(), command.ownerId(), command.paymentCurrency(),
                VALIDITY_MINUTES, lines, confirmationRequired, now);
    }

    /**
     * A reference no existing order carries — the collision retry the {@code References} javadoc always
     * promised and this use case never had (A12). Three draws bound the loop; each collision is ≈10⁻⁹, so
     * two in a row is not a probability, it is a broken random source — surfaced as the exception below
     * rather than as the raw unique-violation 500 a collision used to become. The check-then-insert window
     * that remains is nanoseconds wide and keeps the unique constraint as its backstop.
     */
    private String freshReference() {
        for (int attempt = 0; attempt < 3; attempt++) {
            String reference = References.order();
            if (!orders.existsByReference(reference)) {
                return reference;
            }
        }
        throw new IllegalStateException("Could not draw an unused order reference in 3 attempts");
    }

    /** The cart items matching {@code itemIds}, or the whole cart when {@code itemIds} is empty/null. */
    private static List<CartItem> select(List<CartItem> cart, List<UUID> itemIds) {
        if (itemIds == null || itemIds.isEmpty()) {
            return cart;
        }
        Set<UUID> wanted = Set.copyOf(itemIds);
        return cart.stream().filter(item -> wanted.contains(item.id())).toList();
    }

    /** Bookable check (v1): the excursion still has a live card. Full lead-time/capacity re-check runs at payment. */
    private boolean notBookable(CartItem item) {
        if (item instanceof ExcursionCartItem excursion) {
            return catalog.liveCard(excursion.getExcursion().excursionId()).isEmpty();
        }
        return false;
    }

    /** Check out {@code itemIds} (empty = the whole cart) for the customer {@code ownerId}, priced in {@code paymentCurrency}. */
    public record Command(UUID ownerId, List<UUID> itemIds, Currency paymentCurrency) {
    }

    /**
     * The opened orders — usually one; TWO when the selection mixed instant and on-request lines (the
     * partition, §5 of the design). The instant order (when present) is always first, and {@link #primary()}
     * is the backward-compatible single handle the web response leads with.
     */
    public record CheckedOut(List<Entry> orders) {

        public CheckedOut {
            orders = List.copyOf(orders);
        }

        /** One opened order: its id, human reference and whether it awaits supplier confirmation. */
        public record Entry(UUID orderId, String reference, boolean confirmationRequired) {
        }

        /** The lead order — the instant one when the checkout split, else the only one. */
        public Entry primary() {
            return orders.get(0);
        }
    }
}
