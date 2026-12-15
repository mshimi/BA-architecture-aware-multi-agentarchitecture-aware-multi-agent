package com.example.demo.catalog.internal.external;

import com.example.demo.catalog.internal.domain.excursion.classification.InfoKind;
import com.example.demo.excursionref.BookingFieldType;
import com.example.demo.excursionref.BookingFieldView;
import com.example.demo.excursionref.CategoryView;
import com.example.demo.excursionref.ExcursionRefQueries;
import com.example.demo.excursionref.InfoItemView;
import com.example.demo.excursionref.PrefillSource;
import com.example.demo.excursionref.ReviewPointView;
import com.example.demo.excursionref.TagView;
import com.example.demo.shared.domain.i18n.Translated;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.stereotype.Component;

/**
 * Anti-corruption gateway over the {@code excursionref} module — the single place the catalog module reads the
 * shared reference tables (categories / tags / info-items / review-points / booking-fields): the name lists the view
 * mappers resolve, the {@code active()} re-checks the reference validator and the deactivation listener need, and the
 * full booking-field definition the pricing adapter freezes onto a quote. Wraps {@link ExcursionRefQueries},
 * confining every {@code *View} type and the {@code InfoType}/{@link BookingFieldType}/{@link PrefillSource}
 * enums, and maps to catalog-owned {@code …Info} records with the domain {@link InfoKind} and the gateway-owned
 * {@link FieldType}/{@link Prefill} enums — so no {@code excursionref} type leaks past this gateway.
 */
@Component("catalogExcursionRefGateway")
public class ExcursionRefGateway {

    private final ExcursionRefQueries references;

    ExcursionRefGateway(ExcursionRefQueries references) {
        this.references = references;
    }

    // ── Name lists (resolved once per view assembly) ─────────────────────────────────────────────────

    public List<CategoryInfo> categories() {
        return references.categories().stream().map(ExcursionRefGateway::toCategory).toList();
    }

    public List<TagInfo> tags() {
        return references.tags().stream().map(ExcursionRefGateway::toTag).toList();
    }

    public List<InfoItemInfo> infoItems() {
        return references.infoItems().stream().map(ExcursionRefGateway::toInfoItem).toList();
    }

    public List<ReviewPointInfo> reviewPoints() {
        return references.reviewPoints().stream().map(ExcursionRefGateway::toReviewPoint).toList();
    }

    public List<BookingFieldInfo> bookingFields() {
        return references.bookingFields().stream().map(ExcursionRefGateway::toBookingField).toList();
    }

    // ── Active re-checks ({@code empty} = unknown, present-but-false = inactive) ──────────────────────

    public Optional<Boolean> categoryActive(UUID id) {
        return references.category(id).map(CategoryView.Detail::active);
    }

    public Optional<Boolean> tagActive(UUID id) {
        return references.tag(id).map(TagView.Detail::active);
    }

    public Optional<Boolean> infoItemActive(UUID id) {
        return references.infoItem(id).map(InfoItemView.Detail::active);
    }

    public Optional<Boolean> reviewPointActive(UUID id) {
        return references.reviewPoint(id).map(ReviewPointView.Detail::active);
    }

    public Optional<Boolean> bookingFieldActive(UUID id) {
        return references.bookingField(id).map(BookingFieldView.Detail::active);
    }

    // ── Full booking-field definition (for the pricing adapter) ───────────────────────────────────────

    /** The full booking-field definition (code / type / label / placeholder / help / options / prefill), if it resolves. */
    public Optional<BookingFieldDetailInfo> bookingField(UUID id) {
        return references.bookingField(id).map(ExcursionRefGateway::toBookingFieldDetail);
    }

    // ── Mapping ───────────────────────────────────────────────────────────────────────────────────────

    private static CategoryInfo toCategory(CategoryView.Summary c) {
        return new CategoryInfo(c.id(), c.slug(), c.name(), c.sortOrder());
    }

    private static TagInfo toTag(TagView.Summary t) {
        return new TagInfo(t.id(), t.slug(), t.name());
    }

    private static InfoItemInfo toInfoItem(InfoItemView.Summary i) {
        return new InfoItemInfo(i.id(), toInfoKind(i.type()), i.text(), i.sortOrder());
    }

    private static InfoKind toInfoKind(com.example.demo.excursionref.InfoType type) {
        return type == null ? null : switch (type) {
            case INCLUSION -> InfoKind.INCLUSION;
            case EXCLUSION -> InfoKind.EXCLUSION;
            case WHAT_TO_BRING -> InfoKind.WHAT_TO_BRING;
            case NOTICE -> InfoKind.NOTICE;
        };
    }

    private static ReviewPointInfo toReviewPoint(ReviewPointView.Summary r) {
        return new ReviewPointInfo(r.id(), r.slug(), r.label(), r.sortOrder());
    }

    private static BookingFieldInfo toBookingField(BookingFieldView.Summary b) {
        return new BookingFieldInfo(b.id(), b.code(), toFieldType(b.type()), b.label());
    }

    private static BookingFieldDetailInfo toBookingFieldDetail(BookingFieldView.Detail d) {
        return new BookingFieldDetailInfo(d.code(), toFieldType(d.type()), d.label(), d.placeholder(), d.helpText(),
                d.selectOptions(), toPrefill(d.prefillSource()));
    }

    private static FieldType toFieldType(BookingFieldType type) {
        return type == null ? null : switch (type) {
            case TEXT -> FieldType.TEXT;
            case EMAIL -> FieldType.EMAIL;
            case TEL -> FieldType.TEL;
            case DATE -> FieldType.DATE;
            case SELECT -> FieldType.SELECT;
        };
    }

    private static Prefill toPrefill(PrefillSource source) {
        return source == null ? Prefill.NONE : switch (source) {
            case NONE -> Prefill.NONE;
            case CUSTOMER_FULL_NAME -> Prefill.CUSTOMER_FULL_NAME;
            case CUSTOMER_EMAIL -> Prefill.CUSTOMER_EMAIL;
            case CUSTOMER_PHONE -> Prefill.CUSTOMER_PHONE;
            case CUSTOMER_NATIONALITY -> Prefill.CUSTOMER_NATIONALITY;
            case CUSTOMER_BIRTHDATE -> Prefill.CUSTOMER_BIRTHDATE;
        };
    }

    // ── Catalog-owned DTOs + enums ────────────────────────────────────────────────────────────────────

    /**
     * The catalog module's own view of a category reference: id + slug + translated name + the admin-arranged
     * global position (what an excursion's assigned refs default to when it has no arrangement of its own).
     */
    public record CategoryInfo(UUID id, String slug, Translated<String> name, int sortOrder) {
    }

    /** The catalog module's own view of a tag reference: id + slug + translated name. */
    public record TagInfo(UUID id, String slug, Translated<String> name) {
    }

    /**
     * The catalog module's own view of an info-item reference: id + section kind + translated text. The kind is
     * the catalog-domain {@link InfoKind} — the same vocabulary the excursion's own custom lines use, so the read
     * side can merge shared references and custom lines into one info block.
     */
    public record InfoItemInfo(UUID id, InfoKind kind, Translated<String> text, int sortOrder) {
    }

    /** The catalog module's own view of a review-point reference: id + slug + translated label + global position. */
    public record ReviewPointInfo(UUID id, String slug, Translated<String> label, int sortOrder) {
    }

    /** The catalog module's own view of a booking-field summary: id + code + type + translated label. */
    public record BookingFieldInfo(UUID id, String code, FieldType type, Translated<String> label) {
    }

    /** The catalog module's own view of a full booking-field definition. */
    public record BookingFieldDetailInfo(String code, FieldType type, Translated<String> label,
            Translated<String> placeholder, Translated<String> helpText, List<String> selectOptions, Prefill prefill) {
    }

    /** The shape of data a booking field collects — catalog's own copy of the excursionref field type. */
    public enum FieldType {
        TEXT,
        EMAIL,
        TEL,
        DATE,
        SELECT
    }

    /** Where a booking field's value is pre-filled from — catalog's own copy of the excursionref prefill source. */
    public enum Prefill {
        NONE,
        CUSTOMER_FULL_NAME,
        CUSTOMER_EMAIL,
        CUSTOMER_PHONE,
        CUSTOMER_NATIONALITY,
        CUSTOMER_BIRTHDATE
    }
}
