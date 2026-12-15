package com.example.demo.catalog.internal.domain.excursion;

import com.example.demo.catalog.ExcursionEvent;
import com.example.demo.catalog.internal.domain.commercials.CommercialExcursion;
import com.example.demo.catalog.internal.domain.excursion.content.ContentEdit;
import com.example.demo.catalog.internal.domain.excursion.content.ExcursionContent;
import com.example.demo.catalog.internal.domain.excursion.content.Title;
import com.example.demo.catalog.internal.domain.excursion.media.Media;
import com.example.demo.catalog.internal.domain.excursion.media.MediaEdit;
import com.example.demo.catalog.internal.domain.excursion.publication.Publication;
import com.example.demo.catalog.internal.domain.excursion.publication.PublishReadiness;
import com.example.demo.catalog.internal.domain.excursion.publication.PublishReadinessChecker;
import com.example.demo.catalog.internal.domain.excursion.publication.PublishRequirement;
import com.example.demo.catalog.internal.domain.excursion.publication.ReadinessReport;
import com.example.demo.catalog.internal.domain.excursion.transfer.AreaTransfer;
import com.example.demo.catalog.internal.domain.excursion.confirmation.ConfirmationMode;
import com.example.demo.catalog.internal.domain.excursion.transfer.TransferPolicy;
import com.example.demo.catalog.internal.domain.excursion.transfer.TransferRequirement;
import com.example.demo.catalog.internal.domain.excursion.transfer.TransferEdit;
import com.example.demo.catalog.internal.domain.excursion.cancellation.CancellationPolicy;
import com.example.demo.catalog.internal.domain.excursion.classification.BookingFieldAmendment;
import com.example.demo.catalog.internal.domain.excursion.classification.ClassificationEdit;
import com.example.demo.catalog.internal.domain.excursion.classification.CustomInfoItem;
import com.example.demo.catalog.internal.domain.excursion.classification.ExcursionRefAssignments;
import com.example.demo.catalog.internal.domain.excursion.classification.InfoKind;
import com.example.demo.catalog.internal.domain.excursion.children.ChildrenPolicy;
import com.example.demo.language.Language;
import com.example.demo.media.MediaEvent;
import com.example.demo.shared.domain.i18n.Translated;
import com.example.demo.shared.domain.money.Currency;
import jakarta.persistence.*;

import com.example.demo.shared.domain.time.BusinessTime;
import java.time.Instant;
import java.time.ZoneId;
import org.jspecify.annotations.Nullable;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import lombok.AccessLevel;
import lombok.NoArgsConstructor;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;
import org.springframework.data.domain.AbstractAggregateRoot;

/**
 * Aggregate root for an excursion — the {@code catalog} module's master record for a bookable experience.
 *
 * <p>Carries identity + slug + {@link ExcursionType}, the owning supplier, the publication lifecycle, the
 * single {@link Currency cost currency}, transfer policy, media, editorial content and {@code excursionref}
 * classification, plus the party-size / duration / child-admission constraints, an optional
 * {@link CancellationPolicy} and {@link ChildrenPolicy children policies}, ownership/meta (city, guide
 * languages, …) and audit. Pricing and availability live in the {@code commercials} subdomain, not
 * here. Extends {@code AbstractAggregateRoot} so mutations register {@link ExcursionEvent}s.
 */
@Entity
@Table(name = "excursions")
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class Excursion extends AbstractAggregateRoot<Excursion> implements PublishReadiness, CommercialExcursion {

    /** Primary key. */
    @Id
    private UUID id;

    /**
     * Optimistic-lock guard (A3): every excursion edit is load–modify–save, so without a version two admins
     * editing concurrently silently last-write-win — the loser's committed change is reverted with no trace.
     * With it the stale write fails (mapped to 409 {@code CONCURRENT_EDIT}) and the loser reloads. Primitive
     * {@code long} + a NOT NULL DEFAULT 0 column (the {@code customer_credits} precedent): Hibernate 7's
     * version increment NPEs on a null stored value, so the boxed-and-nullable variant is a trap.
     */
    @jakarta.persistence.Version
    @Column(name = "version", nullable = false)
    private long version;

    /** URL-safe slug; unique across excursions (enforced at the DB level). */
    @Embedded
    @AttributeOverride(name = "value", column = @Column(name = "slug", nullable = false, unique = true))
    private Slug slug;

    /** Pricing / structure type — the hub classification (see {@link ExcursionType}). */
    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private ExcursionType type;

    /** Owning supplier — a loose id reference (see {@link SupplierInfo}); the company name is resolved live. */
    @Embedded
    @AttributeOverride(name = "supplierId", column = @Column(name = "supplier_id", nullable = false))
    private SupplierInfo supplier;

    /** Publication state + its companion data and lifecycle transitions (see {@link Publication}). */
    @Embedded
    @AttributeOverrides({
        @AttributeOverride(name = "status", column = @Column(name = "status", nullable = false)),
        @AttributeOverride(name = "rejectionNote", column = @Column(name = "rejection_note")),
        @AttributeOverride(name = "unpublishReason", column = @Column(name = "unpublish_reason")),
        @AttributeOverride(name = "publishedAt", column = @Column(name = "published_at")),
        @AttributeOverride(name = "publishedBy", column = @Column(name = "published_by"))
    })
    private Publication publication;

    /** A pending scheduled go-live (see {@link #schedulePublication}); null = none. Cleared on publish. */
    @Column(name = "publish_at")
    private java.time.Instant publishAt;

    /**
     * The single currency every monetary value on this excursion is expressed in (prices, brackets, transfer
     * costs). Forced at creation and effectively immutable — every {@code Money} added later must match it.
     */
    @Enumerated(EnumType.STRING)
    @Column(name = "cost_currency", nullable = false, length = 3)
    private Currency costCurrency;

    /** Transfer arrangement — the {@link TransferRequirement} plus per-area rules (see {@link TransferPolicy}). */
    @Embedded
    @AttributeOverrides({
        @AttributeOverride(name = "requirement", column = @Column(name = "transfer_requirement", nullable = false)),
        @AttributeOverride(name = "areaTransfers", column = @Column(name = "area_transfers"))
    })
    private TransferPolicy transferPolicy;

    /**
     * ON-REQUEST feature: whether a booking pays at checkout ({@code INSTANT}, the default every
     * pre-feature excursion keeps) or only after the supplier confirmed the request
     * ({@code ON_REQUEST}). Frozen onto cart items at add-to-cart — changing it here never touches
     * what a customer already has in their basket.
     */
    @Enumerated(EnumType.STRING)
    @Column(name = "confirmation_mode", nullable = false)
    private ConfirmationMode confirmationMode = ConfirmationMode.INSTANT;

    /** Media references — gallery image ids and video ids plus the cover image id (see {@link Media}). */
    @Embedded
    @AttributeOverrides({
        @AttributeOverride(name = "images", column = @Column(name = "images")),
        @AttributeOverride(name = "videos", column = @Column(name = "videos")),
        @AttributeOverride(name = "coverImageId", column = @Column(name = "cover_image_id"))
    })
    private Media media;

    /** Editorial content (see {@link ExcursionContent}); null until a title is set. */
    @Embedded
    @AttributeOverrides({
        @AttributeOverride(name = "title", column = @Column(name = "content_title")),
        @AttributeOverride(name = "shortDescription", column = @Column(name = "content_short_description")),
        @AttributeOverride(name = "longDescription", column = @Column(name = "content_long_description")),
        @AttributeOverride(name = "meetingPoint", column = @Column(name = "content_meeting_point")),
        @AttributeOverride(name = "highlights", column = @Column(name = "content_highlights")),
        @AttributeOverride(name = "itinerary", column = @Column(name = "content_itinerary")),
        @AttributeOverride(name = "contentLanguages", column = @Column(name = "content_languages"))
    })
    private ExcursionContent content;

    /** Assignments to the {@code excursionref} module (see {@link ExcursionRefAssignments}). */
    @Embedded
    @AttributeOverrides({
        @AttributeOverride(name = "categoryIds", column = @Column(name = "category_ids")),
        @AttributeOverride(name = "tagIds", column = @Column(name = "tag_ids")),
        @AttributeOverride(name = "infoItemIds", column = @Column(name = "info_item_ids")),
        @AttributeOverride(name = "customInfoItems", column = @Column(name = "custom_info_items")),
        @AttributeOverride(name = "reviewPointIds", column = @Column(name = "review_point_ids")),
        @AttributeOverride(name = "bookingFields", column = @Column(name = "booking_fields")),
        @AttributeOverride(name = "bookingFieldAmendment", column = @Column(name = "booking_field_amendment")),
        @AttributeOverride(name = "categoryOrder", column = @Column(name = "category_order")),
        @AttributeOverride(name = "infoItemOrder", column = @Column(name = "info_item_order")),
        @AttributeOverride(name = "reviewPointOrder", column = @Column(name = "review_point_order"))
    })
    private ExcursionRefAssignments refAssignments;

    // ── Ownership / meta ─────────────────────────────────────────────────────────────────────────────

    /** Owning city — loose id reference into the {@code geography} module (no import / FK). */
    @Column(name = "city_id")
    private UUID cityId;

    /**
     * An <strong>override</strong> of the city's time zone, or {@code null} to run on the city's — which is what
     * nearly every excursion should do.
     *
     * <p>Nullable on purpose: the zone is a fact about where a product runs, and that is normally its city
     * ({@code geography.City.zoneId}). Re-stating it per excursion would mean re-entering the same string for
     * every product in Hurghada and getting one of them wrong. This exists for the genuine exception — a day trip
     * sold from one city that actually runs in another zone.
     *
     * <p>The aggregate cannot resolve the effective zone alone: the city lives in another module, so it takes the
     * city's zone as an argument ({@link #effectiveZone(ZoneId)}) rather than reaching for it.
     */
    @Column(name = "zone_id", length = 64)
    private String zoneId;

    /** The supplier's own name for this excursion (denormalised label; optional). */
    @Column(name = "supplier_excursion_name")
    private String supplierExcursionName;

    /** Whether spots are limited (a UI/marketing flag). */
    @Column(name = "is_limited", nullable = false)
    private boolean isLimited = false;

    /** Languages the guide speaks (loose {@code language}-module enum values). */
    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "guide_languages")
    private Set<Language> guideLanguages = new LinkedHashSet<>();

    /**
     * Locales editorially approved for search indexing beyond English — SEO batch 3's readiness flag,
     * not a publication revision: saving content stays live immediately, this only gates hreflang,
     * sitemap membership and indexability. English is implied and never stored. The effective ready
     * set is {@code approved ∩ contentLanguages} (computed on the read side), so a content edit that
     * breaks a translation demotes it instead of leaving a stale approval standing.
     */
    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "approved_locales")
    private Set<Language> approvedLocales = new LinkedHashSet<>();

    // ── Constraints ──────────────────────────────────────────────────────────────────────────────────

    /** Allowed party size (default {@code 1..open}). */
    @Embedded
    @AttributeOverrides({
        @AttributeOverride(name = "minPax", column = @Column(name = "min_pax")),
        @AttributeOverride(name = "maxPax", column = @Column(name = "max_pax"))
    })
    private PaxRange paxRange = PaxRange.defaultRange();

    /** Excursion length in minutes; optional (null until set). */
    @Embedded
    @AttributeOverride(name = "minutes", column = @Column(name = "duration_minutes"))
    private Duration duration;

    /** Whether children may join and the minimum age (default: allowed, no minimum). */
    @Embedded
    @AttributeOverrides({
        @AttributeOverride(name = "childrenAllowed", column = @Column(name = "children_allowed")),
        @AttributeOverride(name = "minAge", column = @Column(name = "min_age"))
    })
    private ChildAdmission childAdmission = ChildAdmission.defaultAdmission();

    // ── Policies ─────────────────────────────────────────────────────────────────────────────────────

    /** Refund schedule on cancellation; optional (null until set). Stored as a JSON document. */
    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "cancellation_policy")
    private CancellationPolicy cancellationPolicy;

    /** Child-pricing policies (one per role); stored as a JSON document. */
    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "children_policies")
    private List<ChildrenPolicy> childrenPolicies = new ArrayList<>();

    // ── Audit ────────────────────────────────────────────────────────────────────────────────────────

    @Column(name = "created_by")
    private String createdBy;

    @Enumerated(EnumType.STRING)
    @Column(name = "created_by_role")
    private CreatorRole createdByRole;

    @Column(name = "created_at")
    private Instant createdAt;

    @Column(name = "updated_at")
    private Instant updatedAt;

    /** Package-private all-core-args constructor used by {@link ExcursionBuilder}; new fields keep their defaults. */
    Excursion(UUID id, Slug slug, ExcursionType type, SupplierInfo supplier, Publication publication,
              Currency costCurrency, TransferPolicy transferPolicy, Media media, ExcursionContent content,
              ExcursionRefAssignments refAssignments) {
        this.id = id;
        this.slug = slug;
        this.type = type;
        this.supplier = supplier;
        this.publication = publication;
        this.costCurrency = costCurrency;
        this.transferPolicy = transferPolicy;
        this.media = media;
        this.refAssignments = refAssignments;
        this.content = content;
    }

    // ── Construction ───────────────────────────────────────────────────────────────────────────────

    /**
     * Start building a new excursion (see {@link ExcursionBuilder}). Every required attribute is supplied here;
     * optional attributes are then chained before {@code build()}.
     */
    public static ExcursionBuilder builder(
            Translated<String> title,
            ExcursionType type,
            TransferRequirement transferRequirement,
            SupplierInfo supplier,
            Currency costCurrency) {
        return new ExcursionBuilder(title, type, transferRequirement, supplier, costCurrency);
    }

    /** Register the creation event for a freshly built excursion (called by {@link ExcursionBuilder#build()}). */
    void registerCreated() {
        registerEvent(new ExcursionEvent.ExcursionRegistered(id));
    }

    /** Stamp the audit fields at the end of the build (createdAt == updatedAt for a fresh excursion). */
    void stampCreation(String createdBy, CreatorRole createdByRole) {
        this.createdBy = createdBy;
        this.createdByRole = createdByRole;
        Instant now = Instant.now();
        this.createdAt = now;
        this.updatedAt = now;
    }

    // ── Publication lifecycle ──────────────────────────────────────────────────────────────────────
    // Delegate legality + companion-field invariants to the Publication VO; the aggregate registers the event.
    // Business gates (English content complete, transfer area when required, >=1 active price rule) are
    // application-layer concerns (price rules live in the commercials subdomain).

    /** Submit for review: {@code DRAFT}/{@code REJECTED} → {@code PENDING}. */
    public void submitForReview() {
        this.publication = publication.submit();
        touch();
        registerEvent(new ExcursionEvent.ExcursionStateChanged(id, publication.status()));
    }

    /** Go live: {@code PENDING}/{@code UNPUBLISHED} → {@code PUBLISHED}, recording who published. */
    public void publish(String publishedBy) {
        this.publication = publication.publish(publishedBy);
        this.publishAt = null; // a live excursion has no pending go-live; a stale schedule must not re-fire
        touch();
        registerEvent(new ExcursionEvent.ExcursionPublished(id, publishedBy));
    }

    // ── Scheduled publishing ─────────────────────────────────────────────────────────────────────────

    /**
     * Schedule an automatic go-live: at {@code at}, the {@code ScheduledPublicationJob} runs the same gated
     * publish an admin would (readiness + reference + commercial checks at fire time — scheduling does not
     * pre-approve anything). Only meaningful while not published; the moment must be in the future.
     */
    public void schedulePublication(java.time.Instant at) {
        if (at == null || !at.isAfter(java.time.Instant.now())) {
            throw new ExcursionException.InvalidPublication("the scheduled publish time must be in the future");
        }
        if (publication.status() == com.example.demo.catalog.internal.domain.excursion.publication.ExcursionStatus.PUBLISHED) {
            throw new ExcursionException.InvalidPublication("the excursion is already published");
        }
        this.publishAt = at;
        touch();
    }

    /** Cancel a pending scheduled publication (no-op when none is set). */
    public void clearScheduledPublication() {
        this.publishAt = null;
        touch();
    }

    /** When this excursion should automatically go live, if scheduled; null otherwise. */
    public java.time.Instant publishAt() {
        return publishAt;
    }

    /** Take it down: {@code PUBLISHED} → {@code UNPUBLISHED} (re-publishable). */
    public void unpublish() {
        unpublish(null);
    }

    /**
     * Take it down recording {@code reason} ({@code PUBLISHED} → {@code UNPUBLISHED}) — used by an automatic
     * takedown, e.g. when the owning supplier is suspended / deactivated. A {@code null} reason is a plain
     * manual takedown. The reason is not a readiness failure, so no missing requirements are carried.
     */
    public void unpublish(String reason) {
        this.publication = publication.unpublish(reason);
        touch();
        registerEvent(reason == null
                ? new ExcursionEvent.ExcursionUnpublished(id)
                : new ExcursionEvent.ExcursionUnpublished(id, reason, List.of()));
    }

    /** Reject review with a note: {@code PENDING} → {@code REJECTED}. */
    public void reject(String note) {
        this.publication = publication.reject(note);
        touch();
        registerEvent(new ExcursionEvent.ExcursionStateChanged(id, publication.status()));
    }

    // ── Publication readiness ──────────────────────────────────────────────────────────────────────
    // The (non-persistent) publish checklist: the aggregate coordinates its components, each of which reports the
    // requirements it is missing. Cross-component rules (the meeting point, required only when a guest can book
    // without transfer) live here, where both the content and the transfer policy are visible.

    /** Compute the publication-readiness checklist for this excursion — see {@link ReadinessReport}. */
    public ReadinessReport readinessReport() {
        PublishReadinessChecker checker = new PublishReadinessChecker();
        checkReadiness(checker);
        return checker.report();
    }

    /** The same checklist, with content completeness required in the given (configured) languages. */
    public ReadinessReport readinessReport(java.util.List<com.example.demo.language.Language> requiredLanguages) {
        PublishReadinessChecker checker = new PublishReadinessChecker(requiredLanguages);
        checkReadiness(checker);
        return checker.report();
    }

    @Override
    public void checkReadiness(PublishReadinessChecker checker) {
        if (content == null) {
            checker.require(false, PublishRequirement.TITLE);
            checker.require(false, PublishRequirement.SHORT_DESCRIPTION);
            checker.require(false, PublishRequirement.LONG_DESCRIPTION);
            checker.require(false, PublishRequirement.HIGHLIGHTS);
            checker.require(false, PublishRequirement.ITINERARY);
        } else {
            content.checkReadiness(checker);
        }
        // Meeting point: required only when a guest can book without transfer (they make their own way there).
        if (transferPolicy.canBookWithoutTransfer()) {
            boolean hasMeetingPoint = content != null && content.hasMeetingPointIn(checker.requiredLanguages());
            checker.require(hasMeetingPoint, PublishRequirement.MEETING_POINT);
        }
        media.checkReadiness(checker);
        transferPolicy.checkReadiness(checker);
        refAssignments.checkReadiness(checker);
        checker.require(cancellationPolicy != null, PublishRequirement.CANCELLATION_POLICY);
        // When children are allowed, at least one children (pricing) policy must be in place.
        checker.require(
                !childAdmission.childrenAllowed() || !childrenPolicies.isEmpty(),
                PublishRequirement.CHILDREN_POLICY);
    }

    /**
     * Enforce the "a live excursion stays publishable" invariant: if the excursion is currently
     * {@link ExcursionStatus#PUBLISHED} and an edit has left it no longer ready to publish, take it down
     * automatically ({@code PUBLISHED → UNPUBLISHED}), recording the reason (the missing requirements) and
     * emitting {@link ExcursionEvent.ExcursionUnpublished}. A no-op unless the excursion is published and now
     * incomplete. Called by every mutator that can reduce readiness.
     */
    private void demoteIfNoLongerPublishable() {
        if (!publication.status().isPublished()) {
            return;
        }
        ReadinessReport report = readinessReport();
        if (report.ready()) {
            return;
        }
        List<String> missing = report.missing().stream().map(PublishRequirement::code).toList();
        String reason = "Automatically unpublished — the excursion no longer meets the publish requirements: "
                + String.join(", ", missing);
        this.publication = publication.unpublish(reason);
        touch();
        registerEvent(new ExcursionEvent.ExcursionUnpublished(id, reason, missing));
    }

    // ── Classification (type) ──────────────────────────────────────────────────────────────────────

    /**
     * Change the pricing/structure {@link ExcursionType}. No-op if unchanged; otherwise registers
     * {@link ExcursionEvent.ExcursionTypeChanged} so downstream price rules can cascade.
     */
    public void changeType(ExcursionType newType) {
        Objects.requireNonNull(newType, "type must not be null");
        if (newType != type) {
            ExcursionType previous = type;
            this.type = newType;
            touch();
            registerEvent(new ExcursionEvent.ExcursionTypeChanged(id, previous, newType));
        }
    }

    /**
     * Change the single cost {@link Currency}. No-op if unchanged; otherwise every monetary value on this
     * excursion loses its meaning ("25" EUR is not "25" EGP), so the change is a wipe, never a re-denomination:
     * the aggregate clears its own transfer area rules synchronously (the requirement survives; per-rule
     * unassign events keep the history log honest, and {@code demoteIfNoLongerPublishable} runs inside
     * {@link #updateTransfer}), and registers {@link ExcursionEvent.ExcursionCurrencyChanged} on which the
     * commercials cascade retires all price rules and withdraws all offers. The excursion is then re-priced
     * from scratch in the new currency.
     */
    public void changeCostCurrency(Currency newCurrency) {
        Objects.requireNonNull(newCurrency, "currency must not be null");
        if (newCurrency == costCurrency) {
            return;
        }
        Currency previous = costCurrency;
        this.costCurrency = newCurrency;
        updateTransfer(new TransferEdit.Configure(transferPolicy.requirement(), java.util.List.of()));
        touch();
        registerEvent(new ExcursionEvent.ExcursionCurrencyChanged(id, previous, newCurrency));
    }

    // ── Transfer policy ────────────────────────────────────────────────────────────────────────────

    /**
     * Apply a single transfer change — assign / unassign an area rule, change the requirement, wholesale-
     * configure or withdraw transfer (see {@link TransferEdit}). The aggregate delegates the mechanics to the
     * {@link TransferPolicy} VO (area rules priced in its own {@link #costCurrency}) and turns the returned
     * changes into the matching domain events.
     */
    public void updateTransfer(TransferEdit edit) {
        TransferPolicy.TransferChanges changes = transferPolicy.apply(edit, costCurrency);
        changes.unassigned().forEach(removedId ->
                registerEvent(new ExcursionEvent.AreaTransferUnassigned(id, removedId)));
        changes.requirementChange().ifPresent(rc ->
                registerEvent(new ExcursionEvent.TransferRequirementChanged(id, rc.previous(), rc.next())));
        changes.assigned().forEach(transfer ->
                registerEvent(new ExcursionEvent.AreaTransferAssigned(id, transfer)));
        touch();
        demoteIfNoLongerPublishable();
    }

    // ── Media ──────────────────────────────────────────────────────────────────────────────────────

    /**
     * Apply a single media change — assign / append / reorder / cover / remove an image or video (see
     * {@link MediaEdit}). The aggregate delegates the mechanics to the {@link Media} VO; a removal reports the
     * media id back, which the aggregate turns into a {@link MediaEvent.DeleteRequested} so the underlying file
     * is deleted.
     */
    public void updateMedia(MediaEdit edit) {
        for (UUID removed : media.apply(edit)) {
            registerEvent(new MediaEvent.DeleteRequested.ById(removed.toString()));
        }
        touch();
        demoteIfNoLongerPublishable();
    }

    // ── Content ────────────────────────────────────────────────────────────────────────────────────

    /**
     * Set / replace any subset of the editorial content in one shot — see {@link ContentEdit} for the fields.
     * The aggregate delegates the per-field mechanics to {@link ExcursionContent}; the (required) title seeds
     * the content block when it does not exist yet, every other field requires it to already exist.
     */
    public void updateContent(ContentEdit edit) {
        this.content = ExcursionContent.apply(this.content, edit);
        recordContentChange();
        demoteIfNoLongerPublishable();
    }

    /**
     * Replace the set of locales approved for search indexing (SEO batch 3). English is implied — passing it
     * is tolerated and dropped. Every other locale must be structurally complete in the current content
     * ({@link ExcursionContent#completedLanguages()}), or the whole replace is refused: approving a locale whose
     * translation does not exist would put an untranslated page into hreflang and the sitemap.
     */
    public void approveLocales(Set<Language> locales) {
        Set<Language> requested = new LinkedHashSet<>(locales == null ? Set.of() : locales);
        requested.remove(Language.ENGLISH);
        Set<Language> complete = content == null ? Set.of() : content.completedLanguages().languages();
        for (Language locale : requested) {
            if (!complete.contains(locale)) {
                throw new ExcursionException.LocaleNotTranslated(locale);
            }
        }
        this.approvedLocales = requested;
        touch();
    }

    /** The stored indexing approvals (English implied, never contained); defensive copy. */
    public Set<Language> approvedLocales() {
        return Set.copyOf(approvedLocales);
    }

    /** The languages the content is currently structurally complete in (empty before any content). */
    public Set<Language> completedContentLanguages() {
        return content == null ? Set.of() : content.completedLanguages().languages();
    }

    private void recordContentChange() {
        registerEvent(new ExcursionEvent.ContentChanged(id, content));
        touch();
    }

    /**
     * Replace the URL slug (e.g. re-derived from a changed title). Slug uniqueness is a repository concern —
     * the caller must have checked it before calling. No event: the slug is derived state, and a title change
     * that triggers a re-slug already records {@link ExcursionEvent.ContentChanged}.
     */
    public void changeSlug(Slug newSlug) {
        this.slug = newSlug;
        touch();
    }

    /** The aggregate's id — read by the commercials side to key an excursion's standalone commercial entities. */
    public UUID id() {
        return id;
    }

    /** The current URL slug — read by the write side to report the (possibly re-derived) canonical URL. */
    public String slug() {
        return slug.value();
    }

    /** The owning supplier id — read by the write side to enforce that a supplier edits only its own excursions. */
    public UUID supplierId() {
        return supplier.supplierId();
    }

    /** The pricing/structure {@link ExcursionType} — read by the commercials side to select the price-rule kind. */
    @Override
    public ExcursionType type() {
        return type;
    }

    /** The single cost {@link Currency} — read by the commercials side to denominate price-rule amounts. */
    @Override
    public Currency currency() {
        return costCurrency;
    }

    /** Whether the excursion is currently published — read by the commercials / live side. */
    @Override
    public boolean isPublished() {
        return publication.status().isPublished();
    }

    // ── Booking-quote reads (projected by the booking-quote assembler; the excursion is never mutated) ──

    /** Whether transfer is required / optional / unavailable for this excursion. */
    public TransferRequirement transferRequirement() {
        return transferPolicy.requirement();
    }

    /** ON-REQUEST feature: how bookings of this excursion are confirmed. Never null. */
    public ConfirmationMode confirmationMode() {
        return confirmationMode;
    }

    /** The configured transfer rule for the requested pickup area, if one is assigned. */
    public Optional<AreaTransfer> areaTransfer(UUID areaId) {
        return areaId == null ? Optional.empty() : transferPolicy.areaTransferFor(areaId);
    }

    /** All the excursion's per-area transfer rules; empty when it offers no transfer. */
    public List<AreaTransfer> areaTransfers() {
        return List.copyOf(transferPolicy.areaTransfers());
    }

    /** The excursion's cancellation policy, if one is set. */
    public Optional<CancellationPolicy> cancellationPolicy() {
        return Optional.ofNullable(cancellationPolicy);
    }

    /** The children policy that prices the excursion itself (usage covers EXCURSION), if any is set. */
    public Optional<ChildrenPolicy> excursionChildrenPolicy() {
        return childrenPolicies.stream().filter(ChildrenPolicy::coversExcursion).findFirst();
    }

    /** The children policy that prices transfer (usage covers TRANSFER), if any is set. */
    public Optional<ChildrenPolicy> transferChildrenPolicy() {
        return childrenPolicies.stream().filter(ChildrenPolicy::coversTransfer).findFirst();
    }

    /**
     * Whether guests may still change their booking-field answers after booking, and until how long before the
     * trip starts. Always present — an excursion that never chose one carries the default.
     */
    public BookingFieldAmendment bookingFieldAmendment() {
        return refAssignments.bookingFieldAmendment();
    }

    // ── Excursionref classification (set-replace) ──────────────────────────────────────────────────
    // No events (mirrors the assign/unassign ops); the read side derives assignments from state.

    /**
     * Set / replace any subset of the excursionref classification — categories, tags, info-items,
     * review-points and booking fields (see {@link ClassificationEdit}). The aggregate delegates the mechanics
     * to the {@link ExcursionRefAssignments} VO; each non-null field replaces that whole collection. No events.
     */
    public void updateClassification(ClassificationEdit edit) {
        refAssignments.apply(edit);
        touch();
        demoteIfNoLongerPublishable();
    }

    /**
     * Remove a single excursionref assignment (used to reconcile the excursion when the referenced
     * category / tag / info-item / review-point / booking-field is deactivated). No-op if not assigned; no event
     * (assignments are derived state). Re-checks publish readiness — dropping the last category can auto-unpublish.
     */
    public void unassignCategory(UUID categoryId) {
        refAssignments.unassignCategory(categoryId);
        touch();
        demoteIfNoLongerPublishable();
    }

    public void unassignTag(UUID tagId) {
        refAssignments.unassignTag(tagId);
        touch();
        demoteIfNoLongerPublishable();
    }

    public void unassignInfoItem(UUID infoItemId) {
        refAssignments.unassignInfoItem(infoItemId);
        touch();
        demoteIfNoLongerPublishable();
    }

    public void unassignReviewPoint(UUID reviewPointId) {
        refAssignments.unassignReviewPoint(reviewPointId);
        touch();
        demoteIfNoLongerPublishable();
    }

    public void unassignBookingField(UUID bookingFieldId) {
        refAssignments.unassignBookingField(bookingFieldId);
        touch();
        demoteIfNoLongerPublishable();
    }

    // ── Custom info items (this excursion's own inclusions / exclusions / what-to-bring) ────────────
    // Owned lines beside the shared references (see CustomInfoItem). State-only, no events, and never part of the
    // publish checklist — an excursion is complete without them — so no readiness re-check is needed.

    /** Author a custom info line on this excursion; returns it (with its minted id) for the editor to address. */
    public CustomInfoItem addCustomInfoItem(InfoKind kind, Translated<String> text) {
        CustomInfoItem item = refAssignments.addCustomInfoItem(kind, text);
        touch();
        return item;
    }

    /** Re-author the custom line with the given id (kind and text). */
    public CustomInfoItem updateCustomInfoItem(UUID itemId, InfoKind kind, Translated<String> text) {
        CustomInfoItem item = refAssignments.updateCustomInfoItem(itemId, kind, text);
        touch();
        return item;
    }

    /** Remove the custom line with the given id. */
    public void removeCustomInfoItem(UUID itemId) {
        refAssignments.removeCustomInfoItem(itemId);
        touch();
    }

    /** This excursion's own info lines, in authoring order. */
    public List<CustomInfoItem> customInfoItems() {
        return refAssignments.customInfoItems();
    }

    // ── Per-excursion display order of the assigned refs ───────────────────────────────────────────
    // An excursion may arrange ITS assigned categories / info block / review points; without an arrangement they
    // print in the reference lists' global order. State-only, no events, no readiness impact (a permutation of what
    // is already assigned). One save = one @Version bump, so a concurrent edit is a 409, not a lost arrangement.

    /** Arrange the assigned categories (a permutation of them; {@link ExcursionException.InvalidReorder} otherwise). */
    public void reorderCategories(List<UUID> order) {
        refAssignments.reorderCategories(order);
        touch();
    }

    public void resetCategoryOrder() {
        refAssignments.resetCategoryOrder();
        touch();
    }

    /** Arrange the info block — shared info-item ids and custom line ids in one flat list. */
    public void reorderInfoItems(List<UUID> order) {
        refAssignments.reorderInfoItems(order);
        touch();
    }

    public void resetInfoItemOrder() {
        refAssignments.resetInfoItemOrder();
        touch();
    }

    /** Arrange the assigned review points (a permutation of them). */
    public void reorderReviewPoints(List<UUID> order) {
        refAssignments.reorderReviewPoints(order);
        touch();
    }

    public void resetReviewPointOrder() {
        refAssignments.resetReviewPointOrder();
        touch();
    }

    // ── Ownership / meta / constraints ─────────────────────────────────────────────────────────────
    // State-only; no events.

    public void setCity(UUID cityId) {
        this.cityId = cityId;
        touch();
    }

    /**
     * Override the city's time zone for this excursion, or clear the override with {@code null}.
     *
     * <p>Changes when future lead-time and cancellation deadlines fall for this product. Bookings already sold
     * keep the zone they froze at purchase, so nothing that has been paid for moves.
     */
    public void setZoneOverride(@Nullable String zoneId) {
        this.zoneId = zoneId == null || zoneId.isBlank() ? null : requireZone(zoneId);
        touch();
    }

    /** This excursion's zone override, or {@code null} when it runs on its city's. */
    public @Nullable String zoneOverride() {
        return zoneId;
    }

    /** The owning city's id — the loose reference the effective zone is resolved through. */
    public @Nullable UUID cityId() {
        return cityId;
    }

    /**
     * The zone this excursion's times actually mean, given its city's.
     *
     * <p>Override first, then the city's, then the business's own zone. That last fallback is a safety net for an
     * excursion whose city no longer resolves — not a default to rely on. It is the same value every product used
     * before zones existed, so falling into it is quiet rather than wrong; the caller logs it.
     */
    public ZoneId effectiveZone(@Nullable ZoneId cityZone) {
        if (zoneId != null) {
            return ZoneId.of(zoneId);
        }
        return cityZone != null ? cityZone : BusinessTime.ZONE;
    }

    /** A real, resolvable IANA zone id — rejected here rather than stored and trusted. */
    private static String requireZone(String zoneId) {
        try {
            return ZoneId.of(zoneId.trim()).getId();
        } catch (java.time.DateTimeException e) {
            throw new IllegalArgumentException("unknown time zone: " + zoneId, e);
        }
    }

    public void setSupplierExcursionName(String name) {
        this.supplierExcursionName = (name == null || name.isBlank()) ? null : name.strip();
        touch();
    }

    public void setLimited(boolean limited) {
        this.isLimited = limited;
        touch();
    }

    /**
     * ON-REQUEST feature: switch how bookings of this excursion are confirmed. No publish-gate
     * involvement — both modes are sellable; the event lets the live card refresh its badge.
     */
    public void setConfirmationMode(ConfirmationMode mode) {
        Objects.requireNonNull(mode, "confirmationMode must not be null");
        if (this.confirmationMode == mode) {
            return;
        }
        ConfirmationMode previous = this.confirmationMode;
        this.confirmationMode = mode;
        touch();
        registerEvent(new ExcursionEvent.ConfirmationModeChanged(id, previous, mode));
    }

    public void setPaxRange(PaxRange paxRange) {
        this.paxRange = Objects.requireNonNull(paxRange, "paxRange must not be null");
        touch();
    }

    /** The allowed party size — the {@code CommercialExcursion} read the quoting side gates a party against. */
    @Override
    public PaxRange paxRange() {
        return paxRange;
    }

    public void setDuration(Duration duration) {
        this.duration = Objects.requireNonNull(duration, "duration must not be null");
        touch();
    }

    public void setChildAdmission(ChildAdmission childAdmission) {
        this.childAdmission = Objects.requireNonNull(childAdmission, "childAdmission must not be null");
        touch();
        demoteIfNoLongerPublishable(); // allowing children without a policy drops it below the checklist
    }

    /** The child admission gate — the {@code CommercialExcursion} read the quoting side checks ages against. */
    @Override
    public ChildAdmission childAdmission() {
        return childAdmission;
    }

    public void addGuideLanguage(Language language) {
        guideLanguages.add(Objects.requireNonNull(language, "language must not be null"));
        touch();
    }

    public void removeGuideLanguage(Language language) {
        guideLanguages.remove(language);
        touch();
    }

    public void setGuideLanguages(Set<Language> languages) {
        Set<Language> replacement = new LinkedHashSet<>();
        if (languages != null) {
            languages.forEach(language -> replacement.add(Objects.requireNonNull(language, "language must not be null")));
        }
        this.guideLanguages = replacement;
        touch();
    }

    // ── Cancellation policy ────────────────────────────────────────────────────────────────────────

    /** Set (or replace) the cancellation policy; registers unassign of the previous (if any) + assign. */
    public void setCancellationPolicy(CancellationPolicy policy) {
        Objects.requireNonNull(policy, "policy must not be null");
        CancellationPolicy previous = this.cancellationPolicy;
        this.cancellationPolicy = policy;
        touch();
        if (previous != null) {
            registerEvent(new ExcursionEvent.CancellationPolicyUnassigned(id, previous.id()));
        }
        registerEvent(new ExcursionEvent.CancellationPolicyAssigned(id, policy));
    }

    /** Remove the cancellation policy (no-op if none). */
    public void removeCancellationPolicy() {
        if (cancellationPolicy != null) {
            CancellationPolicy previous = cancellationPolicy;
            this.cancellationPolicy = null;
            touch();
            registerEvent(new ExcursionEvent.CancellationPolicyUnassigned(id, previous.id()));
            demoteIfNoLongerPublishable();
        }
    }

    // ── Children policies ──────────────────────────────────────────────────────────────────────────

    /** Add a children policy; rejects one whose role(s) overlap a policy already assigned. */
    public void addChildrenPolicy(ChildrenPolicy policy) {
        Objects.requireNonNull(policy, "policy must not be null");
        for (ChildrenPolicy existing : childrenPolicies) {
            boolean conflict = (existing.coversExcursion() && policy.coversExcursion())
                    || (existing.coversTransfer() && policy.coversTransfer());
            if (conflict) {
                throw new ExcursionException.ChildrenPolicyUsageConflict(
                        "a children policy already covers that role");
            }
        }
        childrenPolicies.add(policy);
        touch();
        registerEvent(new ExcursionEvent.ChildrenPolicyAssigned(id, policy));
    }

    /** Remove the children policy with the given id. */
    public void removeChildrenPolicy(UUID policyId) {
        Objects.requireNonNull(policyId, "policyId must not be null");
        boolean removed = childrenPolicies.removeIf(policy -> policy.id().equals(policyId));
        if (!removed) {
            throw new ExcursionException.ChildrenPolicyNotFound("no children policy with id " + policyId);
        }
        touch();
        registerEvent(new ExcursionEvent.ChildrenPolicyUnassigned(id, policyId));
        demoteIfNoLongerPublishable(); // removing the last policy while children are allowed drops it below the checklist
    }

    /**
     * Wholesale-replace the children policies (the {@code PUT /children-policies} step): clear the current set
     * and add the given ones, re-checking the one-policy-per-role rule across the new set.
     */
    public void setChildrenPolicies(List<ChildrenPolicy> policies) {
        List<UUID> previousIds = childrenPolicies.stream().map(ChildrenPolicy::id).toList();
        childrenPolicies.clear();
        previousIds.forEach(previousId -> registerEvent(new ExcursionEvent.ChildrenPolicyUnassigned(id, previousId)));
        if (policies != null) {
            policies.forEach(this::addChildrenPolicy);
        }
        touch();
        demoteIfNoLongerPublishable(); // clearing to empty while children are allowed drops it below the checklist
    }

    private void touch() {
        this.updatedAt = Instant.now();
    }

}
