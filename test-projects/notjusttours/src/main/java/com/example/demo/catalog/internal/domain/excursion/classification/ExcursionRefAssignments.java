package com.example.demo.catalog.internal.domain.excursion.classification;

import com.example.demo.catalog.internal.domain.excursion.ExcursionException;
import com.example.demo.catalog.internal.domain.excursion.publication.PublishReadiness;
import com.example.demo.catalog.internal.domain.excursion.publication.PublishReadinessChecker;
import com.example.demo.catalog.internal.domain.excursion.publication.PublishRequirement;
import com.example.demo.shared.domain.i18n.Translated;
import jakarta.persistence.Embeddable;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import java.io.Serializable;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

/**
 * An {@link Excursion}'s assignments to the {@code excursionref} module: its categories, tags, info-items,
 * review-points and booking fields. All are loose id references (raw {@link UUID}) so the modules stay
 * decoupled; each collection is persisted as a single JSON(B) document.
 *
 * <p>The info block is the one place this holds more than references: beside the shared info-item ids sit the
 * excursion's own {@link CustomInfoItem custom lines} — inclusions / exclusions / what-to-bring written for this
 * excursion alone. They are kept here, not in {@code excursionref}, precisely so nothing outside this excursion
 * can list or reuse them; the read side merges both into one info block.
 *
 * <p>A cohesive, mutable concept living on the aggregate — each kind has an {@code assign} / {@code unassign}
 * pair. All attributes are private with no accessors until something outside the aggregate needs to read them;
 * the columns are declared by the embedding entity via {@code @AttributeOverride}.
 */
@Embeddable
public class ExcursionRefAssignments implements Serializable, PublishReadiness {

    /** The most custom info lines one excursion may carry — a guard against the info block becoming an essay. */
    public static final int MAX_CUSTOM_INFO_ITEMS = 20;

    @JdbcTypeCode(SqlTypes.JSON)
    private Set<UUID> categoryIds = new LinkedHashSet<>();

    @JdbcTypeCode(SqlTypes.JSON)
    private Set<UUID> tagIds = new LinkedHashSet<>();

    @JdbcTypeCode(SqlTypes.JSON)
    private Set<UUID> infoItemIds = new LinkedHashSet<>();

    /**
     * The excursion's own info lines (see {@link CustomInfoItem}), in authoring order. Null only on a row written
     * before this existed — every reader and mutator goes through {@link #customItems()}, which substitutes empty.
     */
    @JdbcTypeCode(SqlTypes.JSON)
    private List<CustomInfoItem> customInfoItems = new ArrayList<>();

    @JdbcTypeCode(SqlTypes.JSON)
    private Set<UUID> reviewPointIds = new LinkedHashSet<>();

    @JdbcTypeCode(SqlTypes.JSON)
    private List<BookingFieldAssignment> bookingFields = new ArrayList<>();

    /**
     * The excursion's OWN arrangement of its assigned categories — every assigned id exactly once, in display
     * order — or empty (null on a row written before this existed) when it simply follows the reference lists'
     * global order. Read through {@link #categoryOrder()}; the id SETS above carry no order of their own (they
     * arrive as hash sets), so this list is the only per-excursion order there is.
     */
    @JdbcTypeCode(SqlTypes.JSON)
    private List<UUID> categoryOrder = new ArrayList<>();

    /**
     * The excursion's own arrangement of its info block: ONE flat list over the shared info-item ids AND the custom
     * lines' ids, all kinds together (the read side buckets by kind), or empty = default order.
     */
    @JdbcTypeCode(SqlTypes.JSON)
    private List<UUID> infoItemOrder = new ArrayList<>();

    /** The excursion's own arrangement of its assigned review points, or empty = the global order. */
    @JdbcTypeCode(SqlTypes.JSON)
    private List<UUID> reviewPointOrder = new ArrayList<>();

    /**
     * Whether guests may still change their booking-field answers after booking, and until how long before the
     * trip starts (see {@link BookingFieldAmendment}). Null only on a row written before this existed — read it
     * through {@link #bookingFieldAmendment()}, which substitutes the default.
     */
    @JdbcTypeCode(SqlTypes.JSON)
    private BookingFieldAmendment bookingFieldAmendment = BookingFieldAmendment.defaults();

    protected ExcursionRefAssignments() {
        // for JPA
    }

    /** An empty set of assignments (nothing classified yet). */
    public static ExcursionRefAssignments empty() {
        return new ExcursionRefAssignments();
    }

    // ── Editing ────────────────────────────────────────────────────────────────────────────────────

    /** Apply a (partial) {@link ClassificationEdit}: each non-null field replaces that whole collection. */
    public void apply(ClassificationEdit edit) {
        if (edit.categories() != null) {
            setCategories(edit.categories());
        }
        if (edit.tags() != null) {
            setTags(edit.tags());
        }
        if (edit.infoItems() != null) {
            setInfoItems(edit.infoItems());
        }
        if (edit.reviewPoints() != null) {
            setReviewPoints(edit.reviewPoints());
        }
        if (edit.bookingFields() != null) {
            setBookingFields(edit.bookingFields());
        }
        if (edit.bookingFieldAmendment() != null) {
            setBookingFieldAmendment(edit.bookingFieldAmendment());
        }
    }

    // ── Categories ───────────────────────────────────────────────────────────────────────────────

    public void assignCategory(UUID categoryId) {
        categoryIds.add(Objects.requireNonNull(categoryId, "categoryId must not be null"));
    }

    public void unassignCategory(UUID categoryId) {
        categoryIds.remove(categoryId);
        categoryOrderList().remove(categoryId);
    }

    /** Replace the whole category set (admin Classification tab); an arrangement keeps only what is still assigned. */
    private void setCategories(Set<UUID> ids) {
        categoryIds = replace(ids);
        categoryOrderList().retainAll(categoryIds);
    }

    /**
     * Arrange the assigned categories in this order — a permutation of the assigned set, else
     * {@link ExcursionException.InvalidReorder}. Ids assigned later are not in the list; the read side prints them
     * after the arranged ones (in global order) until the next arrangement absorbs them.
     */
    public void reorderCategories(List<UUID> order) {
        categoryOrder = new ArrayList<>(requirePermutation("category", order, categoryIds));
    }

    /** Forget the excursion's own category order — back to the reference lists' global order. */
    public void resetCategoryOrder() {
        categoryOrder = new ArrayList<>();
    }

    // ── Tags ─────────────────────────────────────────────────────────────────────────────────────

    public void assignTag(UUID tagId) {
        tagIds.add(Objects.requireNonNull(tagId, "tagId must not be null"));
    }

    public void unassignTag(UUID tagId) {
        tagIds.remove(tagId);
    }

    /** Replace the whole tag set (admin Classification tab). */
    private void setTags(Set<UUID> ids) {
        tagIds = replace(ids);
    }

    // ── Info items ───────────────────────────────────────────────────────────────────────────────

    public void assignInfoItem(UUID infoItemId) {
        infoItemIds.add(Objects.requireNonNull(infoItemId, "infoItemId must not be null"));
    }

    public void unassignInfoItem(UUID infoItemId) {
        infoItemIds.remove(infoItemId);
        infoItemOrderList().remove(infoItemId);
    }

    /** Replace the whole shared info-item set (admin Classification tab); the arrangement keeps what still exists. */
    private void setInfoItems(Set<UUID> ids) {
        infoItemIds = replace(ids);
        infoItemOrderList().retainAll(infoBlockIds());
    }

    /**
     * Arrange the info block — a permutation of the shared info-item ids AND the custom lines' ids together, else
     * {@link ExcursionException.InvalidReorder}. One flat list across kinds; the read side buckets by kind.
     */
    public void reorderInfoItems(List<UUID> order) {
        infoItemOrder = new ArrayList<>(requirePermutation("info item", order, infoBlockIds()));
    }

    /** Forget the excursion's own info-block order — back to the default (global order, then custom lines). */
    public void resetInfoItemOrder() {
        infoItemOrder = new ArrayList<>();
    }

    /** Every id the info-block arrangement must name: shared references plus the excursion's own lines. */
    private Set<UUID> infoBlockIds() {
        Set<UUID> ids = new LinkedHashSet<>(infoItemIds);
        customItems().forEach(item -> ids.add(item.id()));
        return ids;
    }

    // ── Custom info items (owned lines, not references) ─────────────────────────────────────────────

    /**
     * Author a new custom line; refused once the excursion carries {@link #MAX_CUSTOM_INFO_ITEMS}. The item's own
     * invariants (kind, English, length) are enforced by {@link CustomInfoItem}.
     *
     * @return the new line, whose id the caller reports back to the editor
     */
    public CustomInfoItem addCustomInfoItem(InfoKind kind, Translated<String> text) {
        List<CustomInfoItem> items = customItems();
        if (items.size() >= MAX_CUSTOM_INFO_ITEMS) {
            throw new ExcursionException.InvalidContent(
                    "an excursion may carry at most " + MAX_CUSTOM_INFO_ITEMS + " custom info items");
        }
        CustomInfoItem item = CustomInfoItem.create(kind, text);
        items.add(item);
        return item;
    }

    /** Re-author the custom line with the given id in place (order kept); unknown id → {@link ExcursionException.CustomInfoItemNotFound}. */
    public CustomInfoItem updateCustomInfoItem(UUID itemId, InfoKind kind, Translated<String> text) {
        Objects.requireNonNull(itemId, "itemId must not be null");
        List<CustomInfoItem> items = customItems();
        for (int i = 0; i < items.size(); i++) {
            if (items.get(i).id().equals(itemId)) {
                CustomInfoItem updated = items.get(i).with(kind, text);
                items.set(i, updated);
                return updated;
            }
        }
        throw new ExcursionException.CustomInfoItemNotFound(itemId);
    }

    /** Remove the custom line with the given id; unknown id → {@link ExcursionException.CustomInfoItemNotFound}. */
    public void removeCustomInfoItem(UUID itemId) {
        Objects.requireNonNull(itemId, "itemId must not be null");
        if (!customItems().removeIf(item -> item.id().equals(itemId))) {
            throw new ExcursionException.CustomInfoItemNotFound(itemId);
        }
        infoItemOrderList().remove(itemId);
    }

    /** The live list, materialised on first touch for a row persisted before the column existed. */
    private List<CustomInfoItem> customItems() {
        if (customInfoItems == null) {
            customInfoItems = new ArrayList<>();
        }
        return customInfoItems;
    }

    // ── Review points ────────────────────────────────────────────────────────────────────────────

    public void assignReviewPoint(UUID reviewPointId) {
        reviewPointIds.add(Objects.requireNonNull(reviewPointId, "reviewPointId must not be null"));
    }

    public void unassignReviewPoint(UUID reviewPointId) {
        reviewPointIds.remove(reviewPointId);
        reviewPointOrderList().remove(reviewPointId);
    }

    /** Replace the whole review-point set (admin Classification tab); an arrangement keeps only what is still assigned. */
    private void setReviewPoints(Set<UUID> ids) {
        reviewPointIds = replace(ids);
        reviewPointOrderList().retainAll(reviewPointIds);
    }

    /** Arrange the assigned review points — a permutation of the assigned set, else {@link ExcursionException.InvalidReorder}. */
    public void reorderReviewPoints(List<UUID> order) {
        reviewPointOrder = new ArrayList<>(requirePermutation("review point", order, reviewPointIds));
    }

    /** Forget the excursion's own review-point order — back to the reference lists' global order. */
    public void resetReviewPointOrder() {
        reviewPointOrder = new ArrayList<>();
    }

    // ── Booking fields ───────────────────────────────────────────────────────────────────────────

    /** Assign (or replace, by booking-field id) a booking-field configuration. */
    public void assignBookingField(BookingFieldAssignment bookingField) {
        Objects.requireNonNull(bookingField, "bookingField must not be null");
        bookingFields.removeIf(existing -> existing.bookingFieldId().equals(bookingField.bookingFieldId()));
        bookingFields.add(bookingField);
    }

    public void unassignBookingField(UUID bookingFieldId) {
        bookingFields.removeIf(existing -> existing.bookingFieldId().equals(bookingFieldId));
    }

    /** Replace the whole booking-field set (admin Classification tab). */
    private void setBookingFields(List<BookingFieldAssignment> assignments) {
        List<BookingFieldAssignment> replacement = new ArrayList<>();
        if (assignments != null) {
            assignments.forEach(assignment ->
                    replacement.add(Objects.requireNonNull(assignment, "bookingField must not be null")));
        }
        bookingFields = replacement;
    }

    // ── Booking-field amendment ──────────────────────────────────────────────────────────────────────

    /** Replace the amendment rule (policy + cut-off). Never null: pass {@link BookingFieldAmendment#defaults()}. */
    private void setBookingFieldAmendment(BookingFieldAmendment amendment) {
        bookingFieldAmendment = Objects.requireNonNull(amendment, "bookingFieldAmendment must not be null");
    }

    // ── Publication readiness ────────────────────────────────────────────────────────────────────────

    /** Report the classification requirement that is not yet met: at least one category must be assigned. */
    @Override
    public void checkReadiness(PublishReadinessChecker checker) {
        checker.require(!categoryIds.isEmpty(), PublishRequirement.CATEGORY);
    }

    private static Set<UUID> replace(Set<UUID> ids) {
        Set<UUID> replacement = new LinkedHashSet<>();
        if (ids != null) {
            ids.forEach(id -> replacement.add(Objects.requireNonNull(id, "id must not be null")));
        }
        return replacement;
    }

    /**
     * An arrangement is a permutation of exactly the assigned ids: nothing missing, nothing unknown, nothing null,
     * nothing twice — otherwise positions would silently mean something else than what the editor showed.
     */
    private static List<UUID> requirePermutation(String kind, List<UUID> order, Set<UUID> assigned) {
        if (order == null) {
            throw new ExcursionException.InvalidReorder("the " + kind + " order is required");
        }
        List<String> problems = new ArrayList<>();
        Set<UUID> seen = new LinkedHashSet<>();
        Set<UUID> duplicated = new LinkedHashSet<>();
        Set<UUID> unknown = new LinkedHashSet<>();
        for (UUID id : order) {
            if (id == null) {
                problems.add("contains a null id");
                continue;
            }
            if (!seen.add(id)) {
                duplicated.add(id);
            }
            if (!assigned.contains(id)) {
                unknown.add(id);
            }
        }
        Set<UUID> missing = new LinkedHashSet<>(assigned);
        missing.removeAll(seen);
        if (!duplicated.isEmpty()) {
            problems.add("duplicated " + duplicated);
        }
        if (!unknown.isEmpty()) {
            problems.add("not assigned " + unknown);
        }
        if (!missing.isEmpty()) {
            problems.add("missing " + missing);
        }
        if (!problems.isEmpty()) {
            throw new ExcursionException.InvalidReorder("the " + kind + " order must list every assigned " + kind
                    + " exactly once — expected " + assigned.size() + " ids, got " + order.size() + ": "
                    + String.join("; ", problems));
        }
        return order;
    }

    // Live lists, materialised on first touch for rows persisted before the columns existed.

    private List<UUID> categoryOrderList() {
        if (categoryOrder == null) {
            categoryOrder = new ArrayList<>();
        }
        return categoryOrder;
    }

    private List<UUID> infoItemOrderList() {
        if (infoItemOrder == null) {
            infoItemOrder = new ArrayList<>();
        }
        return infoItemOrder;
    }

    private List<UUID> reviewPointOrderList() {
        if (reviewPointOrder == null) {
            reviewPointOrder = new ArrayList<>();
        }
        return reviewPointOrder;
    }

    // ── Read accessors (package-private; the aggregate projects these into the read view) ────────────

    Set<UUID> categoryIds() {
        return categoryIds;
    }

    Set<UUID> tagIds() {
        return tagIds;
    }

    Set<UUID> infoItemIds() {
        return infoItemIds;
    }

    /** The excursion's own info lines, in authoring order — a read-only view; empty for a row that has none. */
    public List<CustomInfoItem> customInfoItems() {
        return customInfoItems == null ? List.of() : List.copyOf(customInfoItems);
    }

    Set<UUID> reviewPointIds() {
        return reviewPointIds;
    }

    /** The excursion's own category order — empty when it follows the global order. Read-only. */
    public List<UUID> categoryOrder() {
        return categoryOrder == null ? List.of() : List.copyOf(categoryOrder);
    }

    /** The excursion's own info-block order (shared and custom ids mixed) — empty = default. Read-only. */
    public List<UUID> infoItemOrder() {
        return infoItemOrder == null ? List.of() : List.copyOf(infoItemOrder);
    }

    /** The excursion's own review-point order — empty when it follows the global order. Read-only. */
    public List<UUID> reviewPointOrder() {
        return reviewPointOrder == null ? List.of() : List.copyOf(reviewPointOrder);
    }

    List<BookingFieldAssignment> bookingFields() {
        return bookingFields;
    }

    /** The amendment rule, substituting the default for a row written before the field existed. */
    public BookingFieldAmendment bookingFieldAmendment() {
        return bookingFieldAmendment == null ? BookingFieldAmendment.defaults() : bookingFieldAmendment;
    }

    /**
     * A booking field assigned to the excursion: which field, whether it is required, its {@link Scope}, and
     * its sort order. A loose reference to the {@code excursionref} booking field.
     *
     * <p>Persisted only as a JSON element (the {@code bookingFields} list) — a plain record, not
     * {@code @Embeddable}: an embeddable in a {@code @JdbcTypeCode(JSON)} column routes Hibernate through its
     * structured-JSON serializer instead of the Jackson {@code FormatMapper}. Jackson stores {@code scope} as
     * its enum name.
     */
    public record BookingFieldAssignment(
            UUID bookingFieldId,
            boolean required,
            Scope scope,
            int sortOrder)
            implements Serializable {

        public BookingFieldAssignment {
            Objects.requireNonNull(bookingFieldId, "bookingFieldId must not be null");
            Objects.requireNonNull(scope, "scope must not be null");
        }

        /** Whether the field is collected once per booking or once per participant. */
        public enum Scope {
            PER_BOOKING,
            PER_PARTICIPANT
        }
    }
}