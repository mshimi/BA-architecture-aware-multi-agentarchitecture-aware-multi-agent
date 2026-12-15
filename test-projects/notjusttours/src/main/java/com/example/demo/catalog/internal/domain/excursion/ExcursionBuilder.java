package com.example.demo.catalog.internal.domain.excursion;

import com.example.demo.catalog.internal.domain.excursion.content.ContentEdit;
import com.example.demo.catalog.internal.domain.excursion.content.ExcursionContent;
import com.example.demo.catalog.internal.domain.excursion.content.ItineraryStep;
import com.example.demo.catalog.internal.domain.excursion.media.Media;
import com.example.demo.catalog.internal.domain.excursion.media.MediaEdit;
import com.example.demo.catalog.internal.domain.excursion.media.MediaItem;
import com.example.demo.catalog.internal.domain.excursion.publication.Publication;
import com.example.demo.catalog.internal.domain.excursion.transfer.PickupTimeWindow;
import com.example.demo.catalog.internal.domain.excursion.transfer.TransferPolicy;
import com.example.demo.catalog.internal.domain.excursion.transfer.TransferRequirement;
import com.example.demo.catalog.internal.domain.excursion.transfer.TransferPolicyBuilder;
import com.example.demo.catalog.internal.domain.excursion.cancellation.CancellationPolicy;
import com.example.demo.catalog.internal.domain.excursion.cancellation.CancellationPolicyBuilder;
import com.example.demo.catalog.internal.domain.excursion.classification.BookingFieldAmendment;
import com.example.demo.catalog.internal.domain.excursion.classification.ClassificationEdit;
import com.example.demo.catalog.internal.domain.excursion.classification.ExcursionRefAssignments;
import com.example.demo.catalog.internal.domain.excursion.children.ChildrenPolicy;
import com.example.demo.language.Language;
import com.example.demo.shared.domain.i18n.Translated;
import com.example.demo.shared.domain.money.Currency;
import java.math.BigDecimal;
import java.util.List;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;

// New optional attributes (constraints / policies / ownership / audit) live in this package.

/**
 * Builder for the {@link Excursion} aggregate. Started via
 * {@link Excursion#builder(Translated, ExcursionType, TransferRequirement, SupplierInfo, Currency)}, which takes
 * every <em>required</em> attribute up front; optional attributes are then chained as fluent steps before
 * {@link #build()} assembles the aggregate.
 *
 * <p>Lives in the same package as {@link Excursion} so it can use the aggregate's package-private all-args
 * constructor. Optional attributes are applied through the aggregate's own mutators at {@link #build()} time, so
 * their validation and events are identical to editing the excursion later.
 */
public class ExcursionBuilder {

    // ── Required (supplied to Excursion.builder(...)) ────────────────────────────────────────────────

    /** The per-language title texts (must include an English value). */
    private final Translated<String> title;

    /** The excursion's pricing / structure type (see {@link ExcursionType}). */
    private final ExcursionType type;

    /** Whether transfer is required, optional or unavailable (see {@link TransferRequirement}). */
    private final TransferRequirement transferRequirement;

    /** The owning supplier — loose id plus a denormalised name (see {@link SupplierInfo}). */
    private final SupplierInfo supplier;

    /** The single currency every monetary value on the excursion is expressed in. */
    private final Currency costCurrency;

    // ── Optional (chained before build()) ────────────────────────────────────────────────────────────

    /** Aggregate id; when unset a fresh random id is generated at build time. Lets a caller pre-allocate the
     *  id (e.g. to own uploaded media by it) before the excursion exists. */
    private UUID id;

    /** Per-area transfer rules to assign; each is applied via {@link Excursion#assignAreaTransfer}. */
    private List<AreaTransferInput> areaTransfers;

    /** Gallery images (media id + priority); each is applied via {@link Excursion#assignImage}. */
    private List<MediaItem> galleryImages;

    /** Videos (media id + priority); each is applied via {@link Excursion#assignVideo}. */
    private List<MediaItem> videos;

    /** Cover image id; applied via {@link Excursion#assignImageAsCover}. */
    private UUID coverImageId;

    /** Short description texts; folded into the content at build time (no event). */
    private Translated<String> shortDescription;

    /** Long description texts; folded into the content at build time (no event). */
    private Translated<String> longDescription;

    /** Meeting-point descriptions; folded (with {@link #meetingPointAddress}) into the content at build time (no event). */
    private Translated<String> meetingPointDescriptions;

    /** Meeting-point address; folded (with {@link #meetingPointDescriptions}) into the content at build time (no event). */
    private String meetingPointAddress;

    /** Highlight texts (ordered by list position); folded into the content at build time (no event). */
    private List<Translated<String>> highlights;

    /** Itinerary steps (ordered by list position); folded into the content at build time (no event). */
    private List<ItineraryStep.Texts> itinerary;

    /** {@code excursionref} category ids; assigned onto {@link ExcursionRefAssignments} at build time. */
    private Set<UUID> categories;

    /** {@code excursionref} tag ids; assigned onto {@link ExcursionRefAssignments} at build time. */
    private Set<UUID> tags;

    /** {@code excursionref} info-item ids; assigned onto {@link ExcursionRefAssignments} at build time. */
    private Set<UUID> infoItems;

    /** {@code excursionref} review-point ids; assigned onto {@link ExcursionRefAssignments} at build time. */
    private Set<UUID> reviewPoints;

    /** {@code excursionref} booking-field assignments; assigned onto {@link ExcursionRefAssignments} at build time. */
    private List<ExcursionRefAssignments.BookingFieldAssignment> bookingFields;

    /** Booking-field amendment rule; when unset the {@link BookingFieldAmendment#defaults() default} applies. */
    private BookingFieldAmendment bookingFieldAmendment;

    /** Owning city id (→ geography); applied via {@link Excursion#setCity}. */
    private UUID cityId;

    /** Supplier's own name for the excursion; applied via {@link Excursion#setSupplierExcursionName}. */
    private String supplierExcursionName;

    /** Whether spots are limited; applied via {@link Excursion#setLimited}. */
    private Boolean limited;

    /** Guide languages; applied via {@link Excursion#setGuideLanguages}. */
    private Set<Language> guideLanguages;

    /** Party-size range; applied via {@link Excursion#setPaxRange} (else the aggregate's {@code 1..open} default). */
    private PaxRange paxRange;

    /** Duration; applied via {@link Excursion#setDuration}. */
    private Duration duration;

    /** Child admission; applied via {@link Excursion#setChildAdmission} (else the aggregate's allowed default). */
    private ChildAdmission childAdmission;

    /** Cancellation policy; applied via {@link Excursion#setCancellationPolicy}. */
    private CancellationPolicy cancellationPolicy;

    /** Children policies; each applied via {@link Excursion#addChildrenPolicy}. */
    private List<ChildrenPolicy> childrenPolicies;

    /** Audit — who created the excursion and in what role; stamped at build time. */
    private String createdBy;
    private CreatorRole createdByRole;

    ExcursionBuilder(
            Translated<String> title,
            ExcursionType type,
            TransferRequirement transferRequirement,
            SupplierInfo supplier,
            Currency costCurrency) {
        this.title = Objects.requireNonNull(title, "title is required");
        this.type = Objects.requireNonNull(type, "type is required");
        this.transferRequirement = Objects.requireNonNull(transferRequirement, "transferRequirement is required");
        this.supplier = Objects.requireNonNull(supplier, "supplier is required");
        this.costCurrency = Objects.requireNonNull(costCurrency, "costCurrency is required");
    }

    /** Set the (optional) aggregate id; when unset a fresh random id is generated at {@link #build()} time. */
    public ExcursionBuilder id(UUID id) {
        this.id = id;
        return this;
    }

    /**
     * Set the (optional) per-area transfer rules. They are applied via {@link Excursion#assignAreaTransfer} at
     * {@link #build()} time, so each rule's cost is built in the excursion's own {@link Currency} and the
     * policy's invariants apply (one rule per area, and none may be added when transfer is
     * {@link TransferRequirement#UNAVAILABLE}).
     */
    public ExcursionBuilder areaTransfers(List<AreaTransferInput> areaTransfers) {
        this.areaTransfers = areaTransfers;
        return this;
    }

    /** Set the (optional) cover image id (applied via {@link Excursion#assignImageAsCover}). */
    public ExcursionBuilder coverImage(UUID mediaId) {
        this.coverImageId = mediaId;
        return this;
    }

    /** Set the (optional) gallery images (each applied via {@link Excursion#assignImage}). */
    public ExcursionBuilder galleryImages(List<MediaItem> galleryImages) {
        this.galleryImages = galleryImages;
        return this;
    }

    /** Set the (optional) videos (each applied via {@link Excursion#assignVideo}). */
    public ExcursionBuilder videos(List<MediaItem> videos) {
        this.videos = videos;
        return this;
    }

    /** Set the (optional) short description (folded into the content at build time, no event). */
    public ExcursionBuilder shortDescription(Translated<String> shortDescription) {
        this.shortDescription = shortDescription;
        return this;
    }

    /** Set the (optional) long description (folded into the content at build time, no event). */
    public ExcursionBuilder longDescription(Translated<String> longDescription) {
        this.longDescription = longDescription;
        return this;
    }

    /** Set the (optional) meeting point — per-language descriptions plus an address (folded into the content at build time, no event). */
    public ExcursionBuilder meetingPoint(Translated<String> descriptions, String address) {
        this.meetingPointDescriptions = descriptions;
        this.meetingPointAddress = address;
        return this;
    }

    /** Set the (optional) highlights, ordered by list position (folded into the content at build time, no event). */
    public ExcursionBuilder highlights(List<Translated<String>> highlights) {
        this.highlights = highlights;
        return this;
    }

    /** Set the (optional) itinerary steps, ordered by list position (folded into the content at build time, no event). */
    public ExcursionBuilder itinerary(List<ItineraryStep.Texts> itinerary) {
        this.itinerary = itinerary;
        return this;
    }

    /** Set the (optional) {@code excursionref} category ids. */
    public ExcursionBuilder categories(Set<UUID> categories) {
        this.categories = categories;
        return this;
    }

    /** Set the (optional) {@code excursionref} tag ids. */
    public ExcursionBuilder tags(Set<UUID> tags) {
        this.tags = tags;
        return this;
    }

    /** Set the (optional) {@code excursionref} info-item ids. */
    public ExcursionBuilder infoItems(Set<UUID> infoItems) {
        this.infoItems = infoItems;
        return this;
    }

    /** Set the (optional) {@code excursionref} review-point ids. */
    public ExcursionBuilder reviewPoints(Set<UUID> reviewPoints) {
        this.reviewPoints = reviewPoints;
        return this;
    }

    /** Set the (optional) {@code excursionref} booking-field assignments. */
    public ExcursionBuilder bookingFields(List<ExcursionRefAssignments.BookingFieldAssignment> bookingFields) {
        this.bookingFields = bookingFields;
        return this;
    }

    /**
     * Set the (optional) booking-field amendment rule — whether guests may change their answers after booking
     * and until how long before the start. When unset, {@link BookingFieldAmendment#defaults()} applies
     * (allowed, 24 hours), which is what every excursion gets unless it says otherwise.
     */
    public ExcursionBuilder bookingFieldAmendment(BookingFieldAmendment bookingFieldAmendment) {
        this.bookingFieldAmendment = bookingFieldAmendment;
        return this;
    }

    /** Set the (optional) owning city id (→ geography). */
    public ExcursionBuilder city(UUID cityId) {
        this.cityId = cityId;
        return this;
    }

    /** Set the (optional) supplier's own name for the excursion. */
    public ExcursionBuilder supplierExcursionName(String supplierExcursionName) {
        this.supplierExcursionName = supplierExcursionName;
        return this;
    }

    /** Set the (optional) "limited spots" flag. */
    public ExcursionBuilder limited(boolean limited) {
        this.limited = limited;
        return this;
    }

    /** Set the (optional) guide languages. */
    public ExcursionBuilder guideLanguages(Set<Language> guideLanguages) {
        this.guideLanguages = guideLanguages;
        return this;
    }

    /** Set the (optional) party-size range (else the aggregate default {@code 1..open} applies). */
    public ExcursionBuilder paxRange(PaxRange paxRange) {
        this.paxRange = paxRange;
        return this;
    }

    /** Set the (optional) duration. */
    public ExcursionBuilder duration(Duration duration) {
        this.duration = duration;
        return this;
    }

    /** Set the (optional) child admission (else the aggregate default "allowed" applies). */
    public ExcursionBuilder childAdmission(ChildAdmission childAdmission) {
        this.childAdmission = childAdmission;
        return this;
    }

    /** Set the (optional) cancellation policy. */
    public ExcursionBuilder cancellationPolicy(CancellationPolicy cancellationPolicy) {
        this.cancellationPolicy = cancellationPolicy;
        return this;
    }

    /** Set the (optional) children policies (each applied via {@link Excursion#addChildrenPolicy}). */
    public ExcursionBuilder childrenPolicies(List<ChildrenPolicy> childrenPolicies) {
        this.childrenPolicies = childrenPolicies;
        return this;
    }

    /** Set the (optional) audit — who created the excursion and in what role. */
    public ExcursionBuilder createdBy(String createdBy, CreatorRole createdByRole) {
        this.createdBy = createdBy;
        this.createdByRole = createdByRole;
        return this;
    }

    /**
     * Build the excursion: a fresh {@link UUID} identity, a {@link Slug} generated from the English title, the
     * {@link ExcursionType}, the {@link SupplierInfo}, a {@link TransferPolicy} (starting from the requirement),
     * and the {@link ExcursionContent}. The optional content (short / long description, meeting point, highlights,
     * itinerary) is folded into the content up front via its copy methods, so creation registers no
     * {@code ContentChanged} events; the optional transfer areas and media are then applied through the
     * aggregate's own mutators. The {@link Publication} is always set to its initial {@code DRAFT} state
     * internally — it is not a builder input. Fails if the title has no English value.
     */
    public Excursion build() {
        // English is required: it both anchors the content and is the source for the slug.
        String englishTitle = title.getExact(Language.ENGLISH)
                .orElseThrow(ExcursionException.EnglishTitleRequired::new);

        UUID id = this.id != null ? this.id : UUID.randomUUID();
        Slug slug = Slug.from(englishTitle);
        // Assemble the transfer policy up front (requirement + any area rules, priced in the cost currency) via
        // the builder, so creation registers no transfer events — those are for later edits made through the aggregate.
        TransferPolicyBuilder transferBuilder = new TransferPolicyBuilder(transferRequirement);
        if (areaTransfers != null) {
            areaTransfers.forEach(area -> transferBuilder.area(area.areaId(), area.amount(), area.pickupWindow()));
        }
        TransferPolicy transferPolicy = transferBuilder.build(costCurrency);
        // Publication is not a builder input: a new excursion always starts in DRAFT.
        Publication publication = Publication.initial();

        // Assemble the full content up front via the shared content-edit path (which also denormalizes the
        // content languages), so the initial creation registers no ContentChanged events — those are for later
        // edits made through the aggregate.
        ExcursionContent content = ExcursionContent.apply(null, new ContentEdit(
                title, shortDescription, longDescription, meetingPointDescriptions, meetingPointAddress,
                highlights, itinerary));

        // Assemble the excursionref assignments (categories / tags / info-items / review-points / booking fields).
        ExcursionRefAssignments refAssignments = ExcursionRefAssignments.empty();
        if (categories != null) {
            categories.forEach(refAssignments::assignCategory);
        }
        if (tags != null) {
            tags.forEach(refAssignments::assignTag);
        }
        if (infoItems != null) {
            infoItems.forEach(refAssignments::assignInfoItem);
        }
        if (reviewPoints != null) {
            reviewPoints.forEach(refAssignments::assignReviewPoint);
        }
        if (bookingFields != null) {
            bookingFields.forEach(refAssignments::assignBookingField);
        }
        // Unset leaves the assignments' own default (allowed, 24h before the start).
        if (bookingFieldAmendment != null) {
            refAssignments.apply(ClassificationEdit.ofAmendment(bookingFieldAmendment));
        }

        // Start with empty media; gallery/videos/cover are assigned afterwards (e.g. by the handler) via the
        // aggregate's media methods, which require a non-null Media.
        Media media = new Media(null, null, null);
        Excursion excursion = new Excursion(
                id, slug, type, supplier, publication, costCurrency, transferPolicy, media, content, refAssignments);
        // Register the creation event first, before any optional mutations.
        excursion.registerCreated();

        // ── Optional: media ──
        if (galleryImages != null) {
            for (MediaItem image : galleryImages) {
                excursion.updateMedia(new MediaEdit.AssignImage(image.mediaId(), image.priority()));
            }
        }
        if (videos != null) {
            for (MediaItem video : videos) {
                excursion.updateMedia(new MediaEdit.AssignVideo(video.mediaId(), video.priority()));
            }
        }
        if (coverImageId != null) {
            excursion.updateMedia(new MediaEdit.AssignImageAsCover(coverImageId));
        }

        // ── Optional: ownership / meta / constraints / policies (via aggregate mutators) ──
        if (cityId != null) {
            excursion.setCity(cityId);
        }
        if (supplierExcursionName != null) {
            excursion.setSupplierExcursionName(supplierExcursionName);
        }
        if (limited != null) {
            excursion.setLimited(limited);
        }
        if (guideLanguages != null) {
            excursion.setGuideLanguages(guideLanguages);
        }
        if (paxRange != null) {
            excursion.setPaxRange(paxRange);
        }
        if (duration != null) {
            excursion.setDuration(duration);
        }
        if (childAdmission != null) {
            excursion.setChildAdmission(childAdmission);
        }
        // Always set a cancellation policy — the supplied one, or a default schedule from the builder.
        excursion.setCancellationPolicy(
                cancellationPolicy != null ? cancellationPolicy : new CancellationPolicyBuilder().build());
        if (childrenPolicies != null) {
            childrenPolicies.forEach(excursion::addChildrenPolicy);
        }

        // Stamp audit last, collapsing updatedAt onto createdAt for a fresh excursion.
        excursion.stampCreation(createdBy, createdByRole);

        return excursion;
    }

    /**
     * Input for one optional per-area transfer rule — the attributes {@link Excursion#assignAreaTransfer} needs.
     * The cost {@code amount} is expressed in the excursion's {@link Currency} (added at assign time); the rule's
     * own id is generated internally.
     */
    public record AreaTransferInput(UUID areaId, BigDecimal amount, PickupTimeWindow pickupWindow) {}
}
