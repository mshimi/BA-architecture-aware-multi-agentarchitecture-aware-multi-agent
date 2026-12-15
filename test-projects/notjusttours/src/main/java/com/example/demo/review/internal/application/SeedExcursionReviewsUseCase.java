package com.example.demo.review.internal.application;

import com.example.demo.catalog.ExcursionRatingSource;
import com.example.demo.review.ReviewException;
import com.example.demo.review.internal.domain.ExcursionReview;
import com.example.demo.review.internal.domain.ReviewPointSnapshot;
import com.example.demo.review.internal.domain.ReviewRepository;
import com.example.demo.review.internal.external.CatalogGateway;
import com.example.demo.review.internal.external.ExcursionRefGateway;
import com.example.demo.shared.annotations.UseCase;
import java.time.Duration;
import java.time.Instant;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.UUID;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.transaction.annotation.Transactional;

/**
 * Seeds a batch of admin-made reviews for one excursion — {@code count} rows whose overall ratings land on
 * the requested average <em>exactly</em> (the batch's mean equals the target to rounding), scattered so the
 * distribution reads plausibly rather than as {@code count} identical rows. Each row is born submitted and
 * published, rates the excursion's currently assigned points (so the breakdown bars fill too), is
 * back-dated over the past half year, and is marked {@code adminSeeded} — one flag away from being swept by
 * {@link RemoveSeededReviewsUseCase}.
 *
 * <p>The subject facts come from catalog live at seeding time (not from any booking — there is none):
 * unknown excursion or one without a supplier → {@link ReviewException.SeedingRefused}, since a review row
 * demands both an excursion id and a supplier.
 */
@UseCase
public class SeedExcursionReviewsUseCase {

    static final int MAX_BATCH = 1000;
    private static final int BACKDATE_DAYS = 180;

    private final ReviewRepository reviews;
    private final CatalogGateway catalog;
    private final ExcursionRefGateway excursionRefs;
    private final ApplicationEventPublisher events;
    private final com.example.demo.review.internal.queries.HomepageTestimonials testimonials;

    SeedExcursionReviewsUseCase(ReviewRepository reviews, CatalogGateway catalog,
            ExcursionRefGateway excursionRefs, ApplicationEventPublisher events,
            com.example.demo.review.internal.queries.HomepageTestimonials testimonials) {
        this.reviews = reviews;
        this.catalog = catalog;
        this.excursionRefs = excursionRefs;
        this.events = events;
        this.testimonials = testimonials;
    }

    public record Command(UUID excursionId, int count, double averageRating, UUID adminId) {
    }

    /** Seeds the batch and answers how many rows were made. */
    @Transactional
    public int execute(Command command) {
        if (command.count() < 1 || command.count() > MAX_BATCH) {
            throw new IllegalArgumentException("count must be between 1 and " + MAX_BATCH);
        }
        if (command.averageRating() < 1.0 || command.averageRating() > 5.0) {
            throw new IllegalArgumentException("averageRating must be between 1 and 5");
        }
        CatalogGateway.ExcursionFacts facts = catalog.forExcursion(command.excursionId())
                .orElseThrow(() -> new ReviewException.SeedingRefused(
                        "No excursion " + command.excursionId()));
        if (facts.supplierId() == null) {
            throw new ReviewException.SeedingRefused(
                    "Excursion " + command.excursionId() + " has no supplier to review");
        }
        List<ReviewPointSnapshot> points = excursionRefs.snapshots(facts.reviewPointIds());

        Random random = new Random();
        List<Integer> ratings = scatter(command.count(), command.averageRating(), random);
        Instant now = Instant.now();
        for (int rating : ratings) {
            reviews.save(ExcursionReview.seed(
                    "SEED-" + UUID.randomUUID(),
                    command.adminId(),
                    command.excursionId(),
                    facts.slug(),
                    facts.liveExcursionId(),
                    facts.supplierId(),
                    points,
                    pointRatings(points, rating, random),
                    rating,
                    jitter(rating, random),
                    now.minus(Duration.ofMinutes(random.nextLong(Duration.ofDays(BACKDATE_DAYS).toMinutes())))));
        }
        // Once per batch, after the rows: the live storefront card recomputes its rating figures on commit,
        // and the homepage testimonials snapshot drops — seeded rows are born published and quotable.
        events.publishEvent(new ExcursionRatingSource.Changed(command.excursionId()));
        testimonials.evict();
        return ratings.size();
    }

    /**
     * {@code count} ratings in 1–5 whose mean is the target to rounding: a gaussian scatter around the
     * average for a believable spread, then ±1 corrections on random entries until the sum is exact.
     */
    static List<Integer> scatter(int count, double average, Random random) {
        long targetSum = Math.round(average * count);
        int[] ratings = new int[count];
        long sum = 0;
        for (int i = 0; i < count; i++) {
            ratings[i] = clamp((int) Math.round(average + random.nextGaussian() * 0.8));
            sum += ratings[i];
        }
        // Correct toward the exact target — each pass moves one random entry one step where a step fits.
        while (sum != targetSum) {
            int at = random.nextInt(count);
            if (sum < targetSum && ratings[at] < 5) {
                ratings[at]++;
                sum++;
            } else if (sum > targetSum && ratings[at] > 1) {
                ratings[at]--;
                sum--;
            }
        }
        List<Integer> list = new java.util.ArrayList<>(count);
        for (int rating : ratings) {
            list.add(rating);
        }
        return list;
    }

    /** Every frozen point rated near the overall — the breakdown bars should tell the same story. */
    private static Map<UUID, Integer> pointRatings(List<ReviewPointSnapshot> points, int overall, Random random) {
        Map<UUID, Integer> ratings = new HashMap<>();
        for (ReviewPointSnapshot point : points) {
            ratings.put(point.pointId(), jitter(overall, random));
        }
        return ratings;
    }

    /** The rating, sometimes one step off — identical numbers everywhere would give the batch away. */
    private static int jitter(int rating, Random random) {
        return clamp(rating + (random.nextInt(4) == 0 ? (random.nextBoolean() ? 1 : -1) : 0));
    }

    private static int clamp(int rating) {
        return Math.max(1, Math.min(5, rating));
    }
}
