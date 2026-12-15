package com.example.demo.catalog.internal.web.inputs;

import com.example.demo.catalog.internal.application.usecases.excursion.register.RegisterExcursionCommand;
import com.example.demo.catalog.internal.domain.excursion.ChildAdmission;
import com.example.demo.catalog.internal.domain.excursion.CreatorRole;
import com.example.demo.catalog.internal.domain.excursion.Duration;
import com.example.demo.catalog.internal.domain.excursion.ExcursionBuilder.AreaTransferInput;
import com.example.demo.catalog.internal.domain.excursion.ExcursionType;
import com.example.demo.catalog.internal.domain.excursion.PaxRange;
import com.example.demo.catalog.internal.domain.excursion.cancellation.CancellationTier;
import com.example.demo.catalog.internal.domain.excursion.children.ChildAgeBand;
import com.example.demo.catalog.internal.domain.excursion.classification.ExcursionRefAssignments.BookingFieldAssignment;
import com.example.demo.catalog.internal.domain.excursion.transfer.PickupTimeWindow;
import com.example.demo.catalog.internal.domain.excursion.transfer.TransferRequirement;
import com.example.demo.language.Language;
import com.example.demo.shared.domain.money.Currency;
import com.fasterxml.jackson.annotation.JsonIgnore;
import jakarta.validation.Valid;
import jakarta.validation.constraints.AssertTrue;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import org.springframework.web.multipart.MultipartFile;

/**
 * Shared body for registering a new excursion — the full editorial content, core attributes, transfer,
 * constraints and policies, all cross-field rules, and the mapping into a {@link RegisterExcursionCommand}.
 * Abstract: the concrete variants supply the owner and creator role — {@link SupplierRegisterExcursionRequest}
 * (owner from the authenticated principal, role {@code SUPPLIER}) and {@link AdminRegisterExcursionRequest}
 * (owner from the body's {@code supplierId}, role {@code ADMIN}). Validated with {@code @Valid} at the
 * controller. The editorial content fields are reusable per-field inputs ({@link TitleInput},
 * {@link ShortDescriptionInput}, {@link LongDescriptionInput}, {@link MeetingPointInput},
 * {@link HighlightsInput}, {@link ItineraryInput}) so a later patch can reuse the same shapes; each is
 * {@code @Valid}-cascaded and, except the required title, optional (absent = "not provided").
 */
public abstract class RegisterExcursionRequest {

    // ── Content (reusable per-field inputs) ───────────────────────────────────────────────────────────

    /** Per-language title (required). */
    @NotNull(message = "title is required")
    @Valid
    public TitleInput title;

    /** Per-language short description (optional). */
    @Valid
    public ShortDescriptionInput shortDescription;

    /** Per-language long description (optional). */
    @Valid
    public LongDescriptionInput longDescription;

    /** Meeting point (optional) — per-language description + address. */
    @Valid
    public MeetingPointInput meetingPoint;

    /** Highlights (optional). */
    @Valid
    public HighlightsInput highlights;

    /** Itinerary steps (optional). */
    @Valid
    public ItineraryInput itinerary;

    // ── Attributes ──────────────────────────────────────────────────────────────────────────────────

    /** The city the excursion runs in (required). */
    @NotNull(message = "cityId is required")
    public UUID cityId;

    /** The supplier's own name/reference for the excursion (required). */
    @NotBlank(message = "supplierExcursionName is required")
    @Size(max = 250, message = "supplierExcursionName must not exceed 250 characters")
    public String supplierExcursionName;

    /** Pricing / structure type (shared vs private). */
    @NotNull(message = "type is required")
    public ExcursionType type;

    /** Whether transfer is required, optional or unavailable. */
    @NotNull(message = "transferRequirement is required")
    public TransferRequirement transferRequirement;

    /** The cost currency every monetary value on the excursion is expressed in. */
    @NotNull(message = "currency is required")
    public Currency currency;

    /** Languages the excursion is guided in (optional). */
    public Set<Language> guideLanguages;

    // ── Transfer ────────────────────────────────────────────────────────────────────────────────────

    /** Per-area transfer rules (optional) — must be empty when {@link #transferRequirement} is UNAVAILABLE. */
    @Valid
    public List<TransferAreaInput> transferAreas;

    // ── Constraints ─────────────────────────────────────────────────────────────────────────────────

    /** Allowed party size (optional) — defaults to 1..open when omitted. */
    @Valid
    public PaxRangeInput paxRange;

    /** Duration in minutes (required). */
    @NotNull(message = "duration is required")
    @Valid
    public DurationInput duration;

    /** Child admission rules (required). */
    @NotNull(message = "childAdmission is required")
    @Valid
    public ChildAdmissionInput childAdmission;

    // ── Policies ────────────────────────────────────────────────────────────────────────────────────

    /** Cancellation policy (optional) — when omitted a sensible default schedule is applied at build time. */
    @Valid
    public CancellationPolicy cancellationPolicy;

    /** Children-pricing policies (optional) — at most one per role (see {@link #isChildrenPolicyUsageConsistent}). */
    @Valid
    public List<ChildrenPolicy> childrenPolicies;

    /** ExcursionRef classification (optional) — categories, tags, info-items, review-points, booking fields. */
    @Valid
    public ExcursionRefInput excursionRef;

    /**
     * Booking-field amendment rule (optional) — whether guests may change the answers they gave at checkout and
     * until how long before the start. Omitted applies the default: allowed, 24 hours before the start.
     */
    @Valid
    public BookingFieldAmendmentRequest bookingFieldAmendment;

    // ── Media (uploaded file parts, not JSON) ─────────────────────────────────────────────────────────

    // Media is uploaded as multipart file parts, never via the JSON body: these are @JsonIgnore-d (so a client
    // cannot set them through JSON) and populated by the controller from the request's file parts via the
    // setters below. The use case uploads each part and stores the resulting media id on the excursion. All
    // optional / nullable.

    @JsonIgnore
    private List<MultipartFile> galleryImages;

    @JsonIgnore
    private List<MultipartFile> videos;

    @JsonIgnore
    private MultipartFile coverImage;

    /** Set the gallery image file parts (from the controller's multipart parts, not the JSON body). */
    public void setGalleryImages(List<MultipartFile> galleryImages) {
        this.galleryImages = galleryImages;
    }

    /** Set the video file parts (from the controller's multipart parts, not the JSON body). */
    public void setVideos(List<MultipartFile> videos) {
        this.videos = videos;
    }

    /** Set the cover image file part (from the controller's multipart parts, not the JSON body). */
    public void setCoverImage(MultipartFile coverImage) {
        this.coverImage = coverImage;
    }

    // ── Cross-field rules ───────────────────────────────────────────────────────────────────────────

    /**
     * The meeting point is tied to {@link #transferRequirement}: its description and address must be supplied
     * together (both or neither), and it must be present exactly when transfer is {@code OPTIONAL} or
     * {@code UNAVAILABLE} (the customer meets on-site) and absent when transfer is {@code REQUIRED} (pickup
     * replaces it). Skipped while {@code transferRequirement} is {@code null} — its own {@code @NotNull}
     * reports that.
     */
    @AssertTrue(message = "meetingPoint description and address must be set together, present when transfer is"
            + " OPTIONAL/UNAVAILABLE and absent when transfer is REQUIRED")
    private boolean isMeetingPointConsistent() {
        boolean descriptionPresent = meetingPoint != null && meetingPoint.description() != null;
        boolean addressPresent =
                meetingPoint != null && meetingPoint.address() != null && !meetingPoint.address().isBlank();
        if (descriptionPresent != addressPresent) {
            return false; // both or neither
        }
        if (transferRequirement == null) {
            return true; // @NotNull handles the missing requirement
        }
        boolean meetingPointPresent = descriptionPresent;
        return switch (transferRequirement) {
            case REQUIRED -> !meetingPointPresent;
            case OPTIONAL, UNAVAILABLE -> meetingPointPresent;
        };
    }

    /**
     * A children policy fills at most one role per excursion: no two policies may both cover the excursion
     * role, and no two may both cover the transfer role (a {@code BOTH} usage counts for both). Skipped for a
     * missing list or entries whose usage is null — their own {@code @NotNull}/{@code @Valid} report those.
     */
    @AssertTrue(message = "childrenPolicies usages must not overlap — at most one policy per role (EXCURSION/TRANSFER)")
    private boolean isChildrenPolicyUsageConsistent() {
        if (childrenPolicies == null) {
            return true;
        }
        int excursion = 0;
        int transfer = 0;
        for (ChildrenPolicy policy : childrenPolicies) {
            if (policy == null || policy.usage == null) {
                continue;
            }
            if (policy.usage.coversExcursion()) {
                excursion++;
            }
            if (policy.usage.coversTransfer()) {
                transfer++;
            }
        }
        return excursion <= 1 && transfer <= 1;
    }

    /**
     * Children policies price children, so they only make sense when children are admitted: when
     * {@code childAdmission.childrenAllowed} is {@code false}, no children policy may be supplied. Skipped
     * while {@code childAdmission} is null — its own {@code @NotNull} reports that.
     */
    @AssertTrue(message = "childrenPolicies are not allowed when childAdmission.childrenAllowed is false")
    private boolean isChildrenPoliciesAllowed() {
        boolean childrenDisallowed = childAdmission != null && Boolean.FALSE.equals(childAdmission.childrenAllowed);
        if (!childrenDisallowed) {
            return true;
        }
        return childrenPolicies == null || childrenPolicies.isEmpty();
    }

    /**
     * Transfer area rules are only meaningful when transfer is offered: when {@link #transferRequirement} is
     * {@code UNAVAILABLE} no area rules may be supplied. Skipped while {@code transferRequirement} is null —
     * its own {@code @NotNull} reports that.
     */
    @AssertTrue(message = "transferAreas must be empty when transferRequirement is UNAVAILABLE")
    private boolean isTransferAreasConsistent() {
        if (transferRequirement != TransferRequirement.UNAVAILABLE) {
            return true;
        }
        return transferAreas == null || transferAreas.isEmpty();
    }

    // ── Mapping ─────────────────────────────────────────────────────────────────────────────────────

    /**
     * Map this (already validated) request into a {@link RegisterExcursionCommand} owned by {@code supplierId}
     * and audited to {@code createdBy} / {@code createdByRole}. Package-private: each concrete subclass exposes
     * a public entry point that fixes the creator role (and, for the supplier, takes the owner as an argument).
     * Optional parts map to {@code null} when absent, and each policy's derived {@code sortOrder} is assigned
     * here by list position. Media, the limited flag and guide languages are not part of this request yet, so
     * they map to {@code null}.
     */
    RegisterExcursionCommand toCommand(UUID supplierId, String createdBy, CreatorRole createdByRole) {
        return new RegisterExcursionCommand(
                supplierId,
                title == null ? null : title.value(),
                shortDescription == null ? null : shortDescription.value(),
                longDescription == null ? null : longDescription.value(),
                meetingPoint == null ? null : meetingPoint.description(),
                meetingPoint == null ? null : meetingPoint.address(),
                highlights == null ? null : highlights.value(),
                itinerary == null ? null : itinerary.value(),
                cityId,
                supplierExcursionName,
                type,
                transferRequirement,
                currency,
                toTransferAreas(),
                toPaxRange(),
                toDuration(),
                toChildAdmission(),
                toCancellationPolicy(),
                toChildrenPolicies(),
                excursionRef == null ? null : excursionRef.categories,
                excursionRef == null ? null : excursionRef.tags,
                excursionRef == null ? null : excursionRef.infoItems,
                excursionRef == null ? null : excursionRef.reviewPoints,
                toBookingFields(),
                bookingFieldAmendment == null ? null : bookingFieldAmendment.toAmendment(),
                galleryImages, // uploaded file parts — the use case uploads them and stores the media ids
                videos,
                coverImage,
                false, // limited — not part of the register request
                guideLanguages,
                createdBy,
                createdByRole);
    }

    private List<AreaTransferInput> toTransferAreas() {
        if (transferAreas == null) {
            return null;
        }
        return transferAreas.stream()
                .map(area -> new AreaTransferInput(
                        area.areaId, area.amount, PickupTimeWindow.of(area.earliestMinutes, area.latestMinutes)))
                .toList();
    }

    private PaxRange toPaxRange() {
        if (paxRange == null) {
            return null;
        }
        int min = paxRange.minPax == null ? 1 : paxRange.minPax;
        return new PaxRange(min, paxRange.maxPax);
    }

    private Duration toDuration() {
        return duration == null ? null : new Duration(duration.minutes);
    }

    private ChildAdmission toChildAdmission() {
        return childAdmission == null ? null
                : new ChildAdmission(childAdmission.childrenAllowed, childAdmission.minAge);
    }

    private com.example.demo.catalog.internal.domain.excursion.cancellation.CancellationPolicy toCancellationPolicy() {
        if (cancellationPolicy == null) {
            return null;
        }
        List<CancellationTier> tiers = cancellationPolicy.tiers == null ? List.of()
                : cancellationPolicy.tiers.stream()
                        .map(tier -> new CancellationTier(tier.hoursBeforeDeparture, tier.refundPercent, 0))
                        .toList();
        return com.example.demo.catalog.internal.domain.excursion.cancellation.CancellationPolicy
                .create(cancellationPolicy.name, cancellationPolicy.notes, tiers);
    }

    private List<com.example.demo.catalog.internal.domain.excursion.children.ChildrenPolicy> toChildrenPolicies() {
        if (childrenPolicies == null) {
            return null;
        }
        return childrenPolicies.stream()
                .map(policy -> {
                    List<ChildAgeBand> bands = policy.bands == null ? List.of()
                            : policy.bands.stream()
                                    .map(band -> new ChildAgeBand(
                                            band.label, band.ageFrom, band.ageTo, band.percentage, 0))
                                    .toList();
                    return com.example.demo.catalog.internal.domain.excursion.children.ChildrenPolicy
                            .create(policy.name, policy.usage, bands);
                })
                .toList();
    }

    private List<BookingFieldAssignment> toBookingFields() {
        if (excursionRef == null || excursionRef.bookingFields == null) {
            return null;
        }
        List<BookingFieldInput> fields = excursionRef.bookingFields;
        List<BookingFieldAssignment> assignments = new ArrayList<>(fields.size());
        for (int i = 0; i < fields.size(); i++) {
            BookingFieldInput field = fields.get(i);
            assignments.add(new BookingFieldAssignment(field.bookingFieldId, field.required, field.scope, i));
        }
        return assignments;
    }
}