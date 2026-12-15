package com.example.demo.review.internal.domain;

import com.example.demo.language.Language;
import com.example.demo.review.ReviewEvent;
import com.example.demo.review.ReviewedService;
import jakarta.persistence.Column;
import jakarta.persistence.DiscriminatorColumn;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Index;
import jakarta.persistence.Inheritance;
import jakarta.persistence.InheritanceType;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;
import jakarta.persistence.Version;
import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;
import lombok.AccessLevel;
import lombok.NoArgsConstructor;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;
import org.springframework.data.domain.AbstractAggregateRoot;

/**
 * Abstract root of one review of one fulfilled subject — the single-table base ({@code service_kind}
 * discriminator) with one concrete subtype per reviewed service: {@link ExcursionReview} (the excursion
 * booking as a whole) and {@link TransferReview} (one journey leg — legs can have different suppliers and
 * vehicles, so each is rated on its own). Mirrors the {@code Booking} hierarchy's shape.
 *
 * <p>Opened by the booking-completed listener with the applicable review points frozen onto the row as
 * <strong>content snapshots</strong> ({@link ReviewPointSnapshot} — id, slug, label, icon), so the
 * customer always sees exactly what they were asked, immune to later catalog edits. Filled and sent
 * <strong>once</strong> by the owning customer ({@link #submit}); moderated and published by the admin.
 * A review never expires.
 *
 * <p><strong>What a submission carries:</strong> a 1–5 rating per frozen point (each point optional,
 * unknown points refused), an overall 1–5 rating, an optional comment — plus the platform-wide pieces on
 * every review: a "Not Just Tours" 1–5 rating and an optional comment about the website itself.
 *
 * <p><strong>Gates.</strong> Free text must pass admin moderation ({@link TextModeration} — derived at
 * submit: text present → {@code PENDING}, none → {@code NOT_NEEDED}); ratings alone need no moderation and
 * count into the stats regardless. Public display is double-gated: the customer's consent given at submit
 * (default no) and the admin's {@link #publish()} — publishing a non-consented review is refused in the
 * domain, so it cannot happen from any surface. {@link #isPubliclyVisible()} folds all gates.
 */
@Entity
@Inheritance(strategy = InheritanceType.SINGLE_TABLE)
@DiscriminatorColumn(name = "service_kind")
@Table(name = "reviews",
        uniqueConstraints = @UniqueConstraint(name = "uq_reviews_booking_leg",
                columnNames = {"booking_reference", "leg_index"}),
        indexes = {
                @Index(name = "idx_reviews_owner", columnList = "owner_id"),
                @Index(name = "idx_reviews_excursion", columnList = "excursion_id"),
                @Index(name = "idx_reviews_trip", columnList = "trip_id"),
                @Index(name = "idx_reviews_supplier", columnList = "supplier_id"),
                @Index(name = "idx_reviews_vehicle", columnList = "vehicle_id"),
                // The admin ledger pages newest-first and filters by day over this column.
                @Index(name = "idx_reviews_created", columnList = "created_at")})
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public abstract class Review extends AbstractAggregateRoot<Review> {

    /** The single leg index an excursion review uses — an excursion booking is one subject. */
    public static final int EXCURSION_LEG = 0;

    /** Filling lifecycle: waits for the customer, then sent once. {@code SUBMITTED} is terminal. */
    public enum Status { OPEN, SUBMITTED }

    /** Moderation of the free text only — ratings never wait for it. */
    public enum TextModeration { NOT_NEEDED, PENDING, APPROVED, REJECTED }

    @Id
    private UUID id;

    @Version
    @Column(name = "version")
    private long version;

    @Column(name = "booking_reference", nullable = false)
    private String bookingReference;

    /** {@value #EXCURSION_LEG} for excursions; the leg ordinal for transfers. Never null — NULLs would not collide in the unique pair. */
    @Column(name = "leg_index", nullable = false)
    private int legIndex;

    @Column(name = "owner_id", nullable = false)
    private UUID ownerId;

    /** Who fulfilled the subject — the booking's supplier, or the leg's own supplier for transfers. */
    @Column(name = "supplier_id", nullable = false)
    private UUID supplierId;

    /** The rating topics frozen at registration as content snapshots — immune to later catalog edits. */
    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "review_points")
    private List<ReviewPointSnapshot> reviewPoints = List.of();

    /** The customer's 1–5 answer per frozen point — {@code null} until submitted; points may be skipped. */
    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "point_ratings")
    private Map<UUID, Integer> pointRatings;

    @Column(name = "overall_rating")
    private Integer overallRating;

    @Column(name = "comment", columnDefinition = "text")
    private String comment;

    /** The "Not Just Tours" rating — how the customer rates the platform itself, on every review. */
    @Column(name = "platform_rating")
    private Integer platformRating;

    @Column(name = "website_comment", columnDefinition = "text")
    private String websiteComment;

    /** The customer's choice at submit: may this review (with their info) be shown publicly. Default no. */
    @Column(name = "consent_to_publish", nullable = false)
    private boolean consentToPublish;

    /** The admin's toggle — meaningful only together with {@link #consentToPublish}. */
    @Column(name = "admin_published", nullable = false)
    private boolean adminPublished;

    @Enumerated(EnumType.STRING)
    @Column(name = "text_moderation")
    private TextModeration textModeration;

    /**
     * The language the free text is written in — judged by the ADMIN at text approval, the one moment
     * somebody has actually read it. Null until approved, and on approvals older than the column; a null
     * language ranks last in the storefront's preference but never hides a quote.
     */
    @Enumerated(EnumType.STRING)
    @Column(name = "text_language")
    private Language textLanguage;

    /**
     * The customer's choice at submit: show their first name beside the public quote. Nullable
     * {@code Boolean} on purpose (the {@link #adminSeeded} pattern): ddl-auto cannot add a NOT NULL column
     * to a populated table, and every existing row must read "no" — nobody consented to a question they
     * were never asked.
     */
    @Column(name = "show_name")
    private Boolean showName;

    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false)
    private Status status;

    /**
     * True on a review an ADMIN seeded rather than a customer wrote — the marker that keeps fabricated
     * social proof honest in the database and sweepable in bulk. Nullable {@code Boolean} on purpose:
     * ddl-auto cannot add a NOT NULL column to a populated table, and every existing row means "no".
     */
    @Column(name = "admin_seeded")
    private Boolean adminSeeded;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    @Column(name = "submitted_at")
    private Instant submittedAt;

    /**
     * Base construction shared by the subtypes: identity, subject links, frozen points, OPEN state, and the
     * {@link ReviewEvent.Opened} that lets {@code notification} send the review-request email. Registered
     * here (not in the no-arg JPA constructor), so only a freshly opened review raises it — a review
     * reloaded from the database does not.
     */
    protected Review(UUID id, String bookingReference, int legIndex, UUID ownerId, UUID supplierId,
            List<ReviewPointSnapshot> reviewPoints) {
        if (legIndex < 0) {
            throw new IllegalArgumentException("legIndex must not be negative");
        }
        this.id = id;
        this.bookingReference = requireText(bookingReference, "bookingReference");
        this.legIndex = legIndex;
        this.ownerId = Objects.requireNonNull(ownerId, "ownerId");
        this.supplierId = Objects.requireNonNull(supplierId, "supplierId");
        this.reviewPoints = reviewPoints == null ? List.of() : List.copyOf(reviewPoints);
        this.consentToPublish = false;
        this.adminPublished = false;
        this.status = Status.OPEN;
        this.createdAt = Instant.now();
        registerEvent(new ReviewEvent.Opened(id, ownerId, this.bookingReference));
    }

    /** Which kind of service this review is about — derived from the subtype, part of the read model. */
    public abstract ReviewedService serviceKind();

    /** The reviewed service's id — the excursion id, or the transfer trip id (loose reference). */
    public abstract UUID serviceId();

    /**
     * The customer sends their review — once. Every rating is 1–5; {@code pointRatings} may skip frozen
     * points but must not name unknown ones. Blank texts count as absent. {@code consentToPublish} is the
     * customer's explicit publicity choice (the UI defaults it to {@code false}); {@code showName} is the
     * separate, narrower choice to have their first name shown beside it — meaningless without the consent,
     * but stored as given. Derives the text moderation state: any text present →
     * {@link TextModeration#PENDING}, none → {@link TextModeration#NOT_NEEDED}.
     */
    public void submit(Map<UUID, Integer> pointRatings, int overallRating, String comment,
            int platformRating, String websiteComment, boolean consentToPublish, boolean showName) {
        if (status != Status.OPEN) {
            throw new IllegalStateException("review " + id + " has already been submitted");
        }
        requireRating(overallRating, "overall rating");
        requireRating(platformRating, "platform rating");
        Map<UUID, Integer> ratings = pointRatings == null ? Map.of() : pointRatings;
        Set<UUID> frozenIds = reviewPointIds();
        for (Map.Entry<UUID, Integer> entry : ratings.entrySet()) {
            if (!frozenIds.contains(entry.getKey())) {
                throw new IllegalArgumentException("unknown review point " + entry.getKey());
            }
            requireRating(entry.getValue() == null ? 0 : entry.getValue(), "rating for point " + entry.getKey());
        }
        this.pointRatings = new LinkedHashMap<>(ratings);
        this.overallRating = overallRating;
        this.platformRating = platformRating;
        this.comment = normalize(comment);
        this.websiteComment = normalize(websiteComment);
        this.consentToPublish = consentToPublish;
        this.showName = showName;
        this.status = Status.SUBMITTED;
        this.submittedAt = Instant.now();
        this.textModeration = hasText() ? TextModeration.PENDING : TextModeration.NOT_NEEDED;
    }

    /**
     * The admin clears the free text for display, naming the language it is written in — required, because
     * the admin has just read the text and this is the one moment that judgment is cheap and certain. The
     * storefront prefers quotes matching the visitor's language off this field. Only a submitted review
     * with text can be moderated.
     */
    public void approveText(Language textLanguage) {
        // Validate before mutating: a refused language must leave the moderation state untouched.
        Objects.requireNonNull(textLanguage, "textLanguage");
        requireModeratableText();
        this.textModeration = TextModeration.APPROVED;
        this.textLanguage = textLanguage;
    }

    /** The admin refuses the free text — it stays hidden; the ratings still count into the stats. */
    public void rejectText() {
        requireModeratableText();
        this.textModeration = TextModeration.REJECTED;
    }

    /**
     * The admin shows the review publicly. Refused without the customer's consent — the domain guarantee
     * that a non-consented review can never be exposed. Publishing while the text is still
     * {@code PENDING} is allowed; {@link #isPubliclyVisible()} keeps it invisible until approval.
     */
    public void publish() {
        if (status != Status.SUBMITTED) {
            throw new IllegalStateException("review " + id + " has not been submitted");
        }
        if (!consentToPublish) {
            throw new IllegalStateException("review " + id + " — the customer did not consent to publication");
        }
        this.adminPublished = true;
    }

    /** The admin takes the review off the public surface. Always allowed. */
    public void hide() {
        this.adminPublished = false;
    }

    /**
     * Turns a freshly opened review into an admin-seeded, already-submitted, already-published row — the
     * whole point of a seeded review is to be publicly visible the moment it exists. Reuses {@link #submit}
     * so every content rule holds (1–5 ranges, frozen-point matching, no invented points); text stays absent,
     * so moderation derives to {@code NOT_NEEDED} and nothing lands in the inbox. Back-dates both stamps to
     * {@code at} so a seeded batch reads as reviews that arrived over time, and clears the queued
     * {@code Opened} event — there is no customer to invite. Package-private: only the seed factories call it.
     */
    void seedAsSubmitted(Map<UUID, Integer> pointRatings, int overallRating, int platformRating, Instant at) {
        // showName stays false: a seeded row's "owner" is the admin who minted it, and rendering an
        // operator's directory name under fabricated social proof would be a lie on top of a lie.
        submit(pointRatings, overallRating, null, platformRating, null, true, false);
        this.adminPublished = true;
        this.adminSeeded = true;
        this.createdAt = Objects.requireNonNull(at, "at");
        this.submittedAt = at;
        clearDomainEvents();
    }

    /** All gates folded: submitted + customer consent + admin published + (no text or text approved). */
    public boolean isPubliclyVisible() {
        return status == Status.SUBMITTED && consentToPublish && adminPublished
                && (textModeration == TextModeration.NOT_NEEDED || textModeration == TextModeration.APPROVED);
    }

    private boolean hasText() {
        return comment != null || websiteComment != null;
    }

    private void requireModeratableText() {
        if (status != Status.SUBMITTED || textModeration == null || textModeration == TextModeration.NOT_NEEDED) {
            throw new IllegalStateException("review " + id + " has no text to moderate");
        }
    }

    private static void requireRating(int rating, String what) {
        if (rating < 1 || rating > 5) {
            throw new IllegalArgumentException(what + " must be between 1 and 5");
        }
    }

    private static String normalize(String text) {
        return text == null || text.isBlank() ? null : text.trim();
    }

    private static String requireText(String value, String name) {
        if (value == null || value.isBlank()) {
            throw new IllegalArgumentException(name + " is required");
        }
        return value;
    }

    public UUID id() {
        return id;
    }

    public String bookingReference() {
        return bookingReference;
    }

    public int legIndex() {
        return legIndex;
    }

    public UUID ownerId() {
        return ownerId;
    }

    public UUID supplierId() {
        return supplierId;
    }

    /**
     * The frozen point snapshots — what the customer was (or will be) asked.
     *
     * <p>Null-safe despite the field's {@code = List.of()} initialiser, which Hibernate does not honour: it
     * assigns every mapped field when it hydrates a row, so a {@code review_points} column that is NULL
     * overwrites the empty list with null. Every review the domain creates writes the column, so this is
     * unreachable through the application — but it is one row away from taking down the whole
     * {@code myReviews} list rather than just its own entry, and no listing should be that fragile. Same
     * defence as {@link #pointRatings()} below, for the same reason.
     */
    public List<ReviewPointSnapshot> reviewPoints() {
        return reviewPoints == null ? List.of() : List.copyOf(reviewPoints);
    }

    /** The frozen point ids — the valid keys for {@link #pointRatings()}. */
    public Set<UUID> reviewPointIds() {
        return reviewPoints().stream().map(ReviewPointSnapshot::pointId).collect(Collectors.toUnmodifiableSet());
    }

    public Map<UUID, Integer> pointRatings() {
        return pointRatings == null ? Map.of() : Map.copyOf(pointRatings);
    }

    public Integer overallRating() {
        return overallRating;
    }

    public String comment() {
        return comment;
    }

    public Integer platformRating() {
        return platformRating;
    }

    public String websiteComment() {
        return websiteComment;
    }

    public boolean consentToPublish() {
        return consentToPublish;
    }

    public boolean adminPublished() {
        return adminPublished;
    }

    /** Whether an admin seeded this review rather than a customer writing it. Null-safe: legacy rows are "no". */
    public boolean isAdminSeeded() {
        return Boolean.TRUE.equals(adminSeeded);
    }

    public TextModeration textModeration() {
        return textModeration;
    }

    /** The language of the free text as the admin judged it at approval — null before, and on legacy rows. */
    public Language textLanguage() {
        return textLanguage;
    }

    /** Whether the customer chose to show their name beside the public quote. Null-safe: legacy rows are "no". */
    public boolean showName() {
        return Boolean.TRUE.equals(showName);
    }

    public Status status() {
        return status;
    }

    public Instant createdAt() {
        return createdAt;
    }

    public Instant submittedAt() {
        return submittedAt;
    }
}