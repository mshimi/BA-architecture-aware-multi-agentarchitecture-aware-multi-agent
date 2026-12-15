package com.example.demo.cart.internal.cart.domain;
import com.example.demo.cart.BookingFields;
import com.example.demo.cart.Breakdown;
import com.example.demo.cart.internal.shared.OwnerType;
import com.example.demo.cart.Party;

import com.example.demo.cart.internal.order.domain.OrderItem;
import java.util.List;
import jakarta.persistence.AttributeOverride;
import jakarta.persistence.AttributeOverrides;
import jakarta.persistence.Column;
import jakarta.persistence.Embedded;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Inheritance;
import jakarta.persistence.InheritanceType;
import jakarta.persistence.Table;
import jakarta.persistence.Version;
import java.util.UUID;
import lombok.AccessLevel;
import lombok.NoArgsConstructor;
import org.springframework.data.domain.AbstractAggregateRoot;

/**
 * Aggregate root for a single cart item — <strong>abstract</strong>, so each service kind (excursion, transfer)
 * is a concrete subtype carrying its own booking data. A JPA entity mapped with single-table inheritance (a
 * discriminator per kind), extending {@link AbstractAggregateRoot} so an item can raise domain events — the same
 * aggregate style as the catalog entities. The rest of the fields and behaviour are added as the cart is reshaped.
 */
@Entity
@Table(name = "cart_items", indexes =
        // The badge query's index (cart I4): every storefront page asks "this owner's ACTIVE items".
        // The dev database carries a partial (status = 'ACTIVE') variant under the same name, which
        // ddl-auto=update leaves standing; a fresh schema gets this plain composite.
        @jakarta.persistence.Index(name = "idx_cart_items_owner_active", columnList = "owner_id, owner_type, status"))
@Inheritance(strategy = InheritanceType.SINGLE_TABLE)
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public abstract class CartItem extends AbstractAggregateRoot<CartItem> implements OrderItem {

    /** Shared base constructor for the concrete kinds; a fresh item starts with no extensions. */
    protected CartItem(UUID id, UUID ownerId, OwnerType ownerType, UUID markupId, Party party, State state) {
        this.id = id;
        this.ownerId = ownerId;
        this.ownerType = ownerType;
        this.markupId = markupId;
        this.party = party;
        this.state = state;
        this.extendedCount = 0;
    }

    @Id
    private UUID id;

    /**
     * Optimistic-lock guard (A1). The cart is persisted by re-saving every item it holds, so a request carrying a
     * stale copy of an item could silently overwrite another request's committed change to it — a
     * {@code fillBookingFields} on one item losing to a concurrent add, say. With a version the stale write fails
     * instead of clobbering. {@code Long}, not {@code long}: rows written before the column existed load as null.
     */
    @Version
    @Column(name = "version")
    private Long version;

    /** Identity — the read-only handle an {@link OrderItem} exposes to an order. */
    @Override
    public UUID id() {
        return id;
    }

    /** The item's priced breakdown — the {@link OrderItem} view onto {@link #getBreakdown()}. */
    @Override
    public Breakdown breakdown() {
        return getBreakdown();
    }

    /**
     * Whether this item's booking fields are all filled + valid — the order pay-gate. The base kind carries no
     * fields and is always complete; excursion and transfer items override.
     */
    @Override
    public boolean bookingComplete() {
        return true;
    }

    /**
     * ON-REQUEST: whether the supplier must confirm this item's booking before the customer may pay. The base
     * kind (and transfers — always instant by design) answers {@code false}; excursion items override with the
     * flag frozen from their quote at add time (see docs/features/on-request-booking.md).
     */
    public boolean onRequest() {
        return false;
    }

    /**
     * Apply the customer's booking-field answers. A no-op on the base kind (no fields); excursion and transfer
     * items override to fill their frozen {@link BookingFields}. Lets the fill use cases treat every cart item
     * uniformly.
     */
    public void fillBookingFields(List<BookingFields.AnswerInput> answers) {
        // default: no fields to fill
    }

    /** Whether this item's own hold has lapsed (status EXPIRED or past its {@code validUntil}). */
    public boolean isExpired(java.time.Instant now) {
        return state != null && state.isExpired(now);
    }

    /** The expiry deadline of this item's hold ({@code null} only before the state is set). */
    public java.time.Instant validUntil() {
        return state == null ? null : state.validUntil();
    }

    /** Re-open this item's hold for {@code minutes} from {@code now} — used when a checkout (re-)holds it. */
    public void renewHold(long minutes, java.time.Instant now) {
        this.state = State.active(minutes, now);
    }

    /**
     * Remove this item from its owner's cart — a <strong>soft delete</strong>: the item's hold is expired so it
     * drops out of the active cart (the cart is only an owner's ACTIVE items), while the shared {@code cart_items}
     * row is <em>kept</em> so any order still referencing it (the shared-row order model) keeps its foreign key.
     * Raises {@link CartEvent.ItemRemoved} (published on save); idempotent via {@link State#expire()}. Called
     * through the {@link Cart#removeItem(UUID)} aggregate method, not on a standalone-loaded item.
     */
    public void remove(java.time.Instant at) {
        this.state.expire(at);
        registerEvent(new CartEvent.ItemRemoved(id, ownerId));
    }

    /**
     * Signal that this freshly built item has been added to its owner's cart — raises {@link CartEvent.ItemAdded}
     * (published when the item is saved). Called by {@link Cart#addNewItem(CartItem)} once the cart rules pass.
     */
    void onAddedToCart() {
        registerEvent(new CartEvent.ItemAdded(id, ownerId, ownerType));
    }

    /** Re-own this item onto a customer account (guest → customer cart merge at sign-in / registration). */
    public void reassignToCustomer(UUID customerId) {
        UUID previousOwnerId = this.ownerId;
        this.ownerId = customerId;
        this.ownerType = OwnerType.CUSTOMER;
        registerEvent(new CartEvent.ItemReassigned(id, previousOwnerId, customerId));
    }

    /** The number of checkout-hold extensions so far (the extension budget counter). */
    public int extendedCount() {
        return extendedCount;
    }

    /** Count one more extension (a supersede-and-retry over this item). */
    public void markExtended() {
        this.extendedCount++;
    }

    /** Reset the extension counter — this item was checked out while held by no valid order. */
    public void resetExtension() {
        this.extendedCount = 0;
    }

    @Column(name = "owner_id", nullable = false)
    private UUID ownerId;

    @Enumerated(EnumType.STRING)
    @Column(name = "owner_type", nullable = false)
    private OwnerType ownerType;

    /** The markup applied when pricing this item (the {@code markup} module's id). */
    @Column(name = "markup_id", nullable = false)
    private UUID markupId;

    /** The travelling party (adults + children's ages), an embedded value object — one column per attribute. */
    @Embedded
    @AttributeOverrides({
        @AttributeOverride(name = "adults", column = @Column(name = "adults", nullable = false)),
        @AttributeOverride(name = "children", column = @Column(name = "children", nullable = false))
    })
    private Party party;

    /** Lifecycle state (status + timestamps), an embedded value object — one column per attribute. */
    @Embedded
    @AttributeOverrides({
        @AttributeOverride(name = "status", column = @Column(name = "status", nullable = false)),
        @AttributeOverride(name = "createdAt", column = @Column(name = "created_at", nullable = false)),
        @AttributeOverride(name = "validUntil", column = @Column(name = "valid_until", nullable = false)),
        @AttributeOverride(name = "expiredAt", column = @Column(name = "expired_at"))
    })
    private State state;

    /**
     * How many times this item's checkout hold has been extended by a supersede-and-retry (the extension budget —
     * see the checkout use case). Reset to 0 when checked out while held by no valid order; incremented on each
     * supersede; a hard cap stops a customer from holding an item indefinitely by re-clicking checkout.
     *
     * <p>{@code columnDefinition} carries a DB default so {@code ddl-auto=update} can add this NOT NULL column to
     * an already-populated {@code cart_items} table (an ALTER without a default fails on existing rows).
     */
    @Column(name = "extended_count", nullable = false, columnDefinition = "integer default 0")
    private int extendedCount;

    /** The travelling party — exposed to concrete kinds for their {@link #equals(Object)} comparison. */
    Party party() {
        return party;
    }

    /** The travelling party (adults + children's ages). */
    public Party getParty() {
        return party;
    }

    /** When this item was priced — the resolved markup id ({@code markup} module). */
    public UUID getMarkupId() {
        return markupId;
    }

    /**
     * The priced {@link Breakdown} of this item — total cost, markup and total sales with its service-specific
     * lines. Each concrete kind stores and returns its own typed breakdown (an {@code ExcursionBreakdown} or a
     * {@code TransferBreakdown}), frozen when the item is priced.
     */
    public abstract Breakdown getBreakdown();

    /**
     * Value equality by the booking <em>selection</em> — implemented per concrete kind (e.g. an excursion compares
     * its type, party, departure and excursion), so duplicate selections can be detected. Not identity-based.
     */
    @Override
    public abstract boolean equals(Object o);
}
