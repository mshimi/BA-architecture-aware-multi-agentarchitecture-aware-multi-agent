package com.example.demo.review.internal.web;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.example.demo.fulfilment.internal.domain.agreement.AgreementStatus;
import com.example.demo.fulfilment.internal.domain.agreement.BookingReference;
import com.example.demo.fulfilment.internal.domain.agreement.BookingState;
import com.example.demo.fulfilment.internal.domain.excursion.ExcursionBooking;
import com.example.demo.fulfilment.internal.domain.excursion.ExcursionRef;
import com.example.demo.fulfilment.internal.domain.excursion.Trip;
import com.example.demo.fulfilment.internal.domain.lifecycle.CustomerState;
import com.example.demo.iam.AuthenticatedUser;
import com.example.demo.iam.Role;
import com.example.demo.language.Language;
import com.example.demo.review.internal.domain.ExcursionReview;
import com.example.demo.review.internal.domain.Review;
import com.example.demo.review.internal.domain.ReviewPointSnapshot;
import com.example.demo.review.internal.domain.ReviewRepository;
import com.example.demo.security.TokenService;
import com.example.demo.shared.domain.i18n.Translated;
import com.example.demo.shared.inputs.Email;
import jakarta.servlet.http.Cookie;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.AbstractMockHttpServletRequestBuilder;
import org.springframework.transaction.annotation.Transactional;

/**
 * The three review web surfaces end to end: the customer lists and submits (once — then 409; foreign →
 * 404), the admin moderates and publishes (consent-guarded → 409), and the public surface serves only
 * fully gated reviews and the stats — without owner ids. {@code @Transactional} — rolls back, no residue.
 */
@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class ReviewWebIntegrationTest {

    private static final UUID CUSTOMER = UUID.randomUUID();
    private static final UUID POINT = UUID.randomUUID();

    @Autowired
    MockMvc mockMvc;

    @Autowired
    TokenService tokenService;

    @Autowired
    ReviewRepository reviews;

    @Autowired
    com.example.demo.fulfilment.internal.domain.agreement.BookingRepository fulfilmentBookings;

    private String tokenFor(UUID id, Role role) {
        return "Bearer " + tokenService.issue(new AuthenticatedUser(
                id, new Email("r@example.com"), "Rita", role, null, false));
    }

    private <B extends AbstractMockHttpServletRequestBuilder<B>> B as(B builder, UUID id, Role role) {
        return builder.header("Authorization", tokenFor(id, role))
                .cookie(new Cookie("XSRF-TOKEN", "t")).header("X-XSRF-TOKEN", "t");
    }

    private Review openReview(UUID owner) {
        return reviews.save(ExcursionReview.open("BKG-WEB-" + UUID.randomUUID().toString().substring(0, 8),
                owner, UUID.randomUUID(), "sunset-cruise", null, UUID.randomUUID(),
                List.of(new ReviewPointSnapshot(POINT, "guide",
                        new Translated<>(Map.of(Language.ENGLISH, "Guide")), null))));
    }

    private static String submitBody(boolean consent, String comment) {
        return """
                {"pointRatings":{"%s":5},"overallRating":5,"comment":%s,
                 "platformRating":4,"consentToPublish":%s}"""
                .formatted(POINT, comment == null ? "null" : '"' + comment + '"', consent);
    }

    // ── customer ─────────────────────────────────────────────────────────────────

    @Test
    void theCustomerSeesTheirOpenReviewWithItsPoints() throws Exception {
        openReview(CUSTOMER);

        mockMvc.perform(get("/api/customer/reviews").header("Authorization", tokenFor(CUSTOMER, Role.CUSTOMER)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0].submitted").value(false))
                .andExpect(jsonPath("$[0].reviewPointIds[0]").value(POINT.toString()))
                .andExpect(jsonPath("$[0].points[0].pointId").value(POINT.toString()))
                .andExpect(jsonPath("$[0].points[0].slug").value("guide"));
    }

    @Test
    void submittingWorksOnceThenConflicts() throws Exception {
        Review review = openReview(CUSTOMER);

        mockMvc.perform(as(post("/api/customer/reviews/{id}/submit", review.id()), CUSTOMER, Role.CUSTOMER)
                        .contentType(MediaType.APPLICATION_JSON).content(submitBody(false, null)))
                .andExpect(status().isNoContent());

        mockMvc.perform(as(post("/api/customer/reviews/{id}/submit", review.id()), CUSTOMER, Role.CUSTOMER)
                        .contentType(MediaType.APPLICATION_JSON).content(submitBody(false, null)))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("CONFLICT"));
    }

    @Test
    void theBookingRouteReturnsAnAlreadyOpenRowWithLabelledPointsAndMintsNoSecond() throws Exception {
        Review review = openReview(CUSTOMER);
        String reference = review.bookingReference();

        mockMvc.perform(get("/api/customer/reviews/booking/{reference}", reference)
                        .header("Authorization", tokenFor(CUSTOMER, Role.CUSTOMER)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(review.id().toString()))
                .andExpect(jsonPath("$.submitted").value(false))
                .andExpect(jsonPath("$.points[0].pointId").value(POINT.toString()))
                .andExpect(jsonPath("$.points[0].slug").value("guide"));

        mockMvc.perform(get("/api/customer/reviews/booking/{reference}", reference)
                        .header("Authorization", tokenFor(CUSTOMER, Role.CUSTOMER)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(review.id().toString()));
    }

    @Test
    void theBookingRouteIsNotFoundForUnknownAndForeignReferences() throws Exception {
        // Unknown everywhere — fulfilment holds no such booking either.
        mockMvc.perform(get("/api/customer/reviews/booking/{reference}", "BKG-NOPE")
                        .header("Authorization", tokenFor(CUSTOMER, Role.CUSTOMER)))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("NOT_FOUND"));

        // An existing row, but someone else's — answers exactly like the unknown one.
        Review foreign = openReview(UUID.randomUUID());
        mockMvc.perform(get("/api/customer/reviews/booking/{reference}", foreign.bookingReference())
                        .header("Authorization", tokenFor(CUSTOMER, Role.CUSTOMER)))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("NOT_FOUND"));
    }

    @Test
    void aCompletedFulfilmentBookingIsLazilyOpenedAndTheSubmitStampsItsTrip() throws Exception {
        // The one test across the whole seam: a real COMPLETED excursion booking in fulfilment, no review
        // row yet — the GET mints it, the submit stamps the trip.
        String reference = "BKG-SEAM-" + UUID.randomUUID().toString().substring(0, 6);
        Trip trip = Trip.builder()
                .id(UUID.randomUUID())
                .excursionRef(ExcursionRef.of(UUID.randomUUID(), "seam-cruise", UUID.randomUUID()))
                .customerState(CustomerState.of(CustomerState.Status.COMPLETED,
                        Instant.parse("2026-08-09T18:00:00Z"), null, null))
                .build();
        fulfilmentBookings.save(ExcursionBooking.builder()
                .id(UUID.randomUUID())
                .reference(BookingReference.of(reference))
                .ownerId(CUSTOMER)
                .agreementStatus(AgreementStatus.LIVE)
                .state(BookingState.of(BookingState.Status.OPEN, Instant.parse("2026-08-01T09:00:00Z"), null, null))
                .createdAt(Instant.parse("2026-08-01T09:00:00Z"))
                .payments(List.of())
                .trip(trip)
                .build());

        mockMvc.perform(get("/api/customer/reviews/booking/{reference}", reference)
                        .header("Authorization", tokenFor(CUSTOMER, Role.CUSTOMER)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.bookingReference").value(reference))
                .andExpect(jsonPath("$.submitted").value(false));

        Review minted = reviews.findByBookingReferenceAndLegIndex(reference, Review.EXCURSION_LEG).orElseThrow();
        mockMvc.perform(as(post("/api/customer/reviews/{id}/submit", minted.id()), CUSTOMER, Role.CUSTOMER)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"pointRatings\":{},\"overallRating\":4,\"platformRating\":5,"
                                + "\"consentToPublish\":false}"))
                .andExpect(status().isNoContent());

        ExcursionBooking reloaded = (ExcursionBooking) fulfilmentBookings.findByReference(reference).orElseThrow();
        org.assertj.core.api.Assertions.assertThat(reloaded.trip().reviewRating()).isEqualTo(4);
        org.assertj.core.api.Assertions.assertThat(reloaded.trip().reviewedAt()).isNotNull();
    }

    @Test
    void aTransferBookingOpensOneReviewPerCompletedLegThroughTheLegsRoute() throws Exception {
        // The transfer seam end to end: a real booking with a completed outbound and a return still ahead —
        // the legs GET mints exactly the outbound's row; the second visit returns it, no second mint.
        String reference = "BKG-TSEAM-" + UUID.randomUUID().toString().substring(0, 6);
        var ran = com.example.demo.fulfilment.internal.domain.transfer.Ride.builder()
                .id(UUID.randomUUID())
                .customerState(CustomerState.of(CustomerState.Status.COMPLETED,
                        Instant.parse("2026-08-09T18:00:00Z"), null, null))
                .date(java.time.LocalDate.of(2026, 8, 9))
                .origin(com.example.demo.fulfilment.internal.domain.service.Origin.of(
                        com.example.demo.fulfilment.internal.domain.service.Origin.Kind.ORIGINAL, null, null,
                        Instant.parse("2026-08-01T09:00:00Z"), null, null))
                .routeRef(com.example.demo.fulfilment.internal.domain.transfer.RouteRef.of(
                        UUID.randomUUID(), UUID.randomUUID()))
                .from(com.example.demo.fulfilment.internal.domain.service.Place.of(UUID.randomUUID(),
                        new Translated<>(Map.of(Language.ENGLISH, "Airport")),
                        com.example.demo.fulfilment.internal.domain.service.LocationType.AIRPORT, null))
                .to(com.example.demo.fulfilment.internal.domain.service.Place.of(UUID.randomUUID(),
                        new Translated<>(Map.of(Language.ENGLISH, "Hotel")),
                        com.example.demo.fulfilment.internal.domain.service.LocationType.HOTEL, null))
                .build();
        var ahead = com.example.demo.fulfilment.internal.domain.transfer.Ride.builder()
                .id(UUID.randomUUID())
                .customerState(CustomerState.of(CustomerState.Status.CONFIRMED,
                        Instant.parse("2026-08-01T09:00:00Z"), null, null))
                .date(java.time.LocalDate.of(2026, 8, 16))
                .origin(com.example.demo.fulfilment.internal.domain.service.Origin.of(
                        com.example.demo.fulfilment.internal.domain.service.Origin.Kind.ORIGINAL, null, null,
                        Instant.parse("2026-08-01T09:00:01Z"), null, null))
                .routeRef(com.example.demo.fulfilment.internal.domain.transfer.RouteRef.of(
                        UUID.randomUUID(), UUID.randomUUID()))
                .build();
        fulfilmentBookings.save(com.example.demo.fulfilment.internal.domain.transfer.TransferBooking.builder()
                .id(UUID.randomUUID())
                .reference(BookingReference.of(reference))
                .ownerId(CUSTOMER)
                .agreementStatus(AgreementStatus.LIVE)
                .state(BookingState.of(BookingState.Status.OPEN, Instant.parse("2026-08-01T09:00:00Z"), null, null))
                .createdAt(Instant.parse("2026-08-01T09:00:00Z"))
                .payments(List.of())
                .rides(com.example.demo.fulfilment.internal.domain.transfer.Rides.of(List.of(ran, ahead)))
                .build());

        mockMvc.perform(get("/api/customer/reviews/booking/{reference}/legs", reference)
                        .header("Authorization", tokenFor(CUSTOMER, Role.CUSTOMER)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0].legIndex").value(0))
                .andExpect(jsonPath("$[0].serviceKind").value("TRANSFER"))
                .andExpect(jsonPath("$[0].submitted").value(false));

        mockMvc.perform(get("/api/customer/reviews/booking/{reference}/legs", reference)
                        .header("Authorization", tokenFor(CUSTOMER, Role.CUSTOMER)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(1));
        org.assertj.core.api.Assertions.assertThat(
                reviews.findByBookingReferenceAndLegIndex(reference, 0)).isPresent();
        org.assertj.core.api.Assertions.assertThat(
                reviews.findByBookingReferenceAndLegIndex(reference, 1)).isEmpty();

        // The excursion-only sibling must refuse the transfer's leg-0 row, not dress it up as its own.
        mockMvc.perform(get("/api/customer/reviews/booking/{reference}", reference)
                        .header("Authorization", tokenFor(CUSTOMER, Role.CUSTOMER)))
                .andExpect(status().isNotFound());
    }

    @Test
    void theLegsRouteAnswersAnExcursionBookingWithASingleEntry() throws Exception {
        Review review = openReview(CUSTOMER);

        mockMvc.perform(get("/api/customer/reviews/booking/{reference}/legs", review.bookingReference())
                        .header("Authorization", tokenFor(CUSTOMER, Role.CUSTOMER)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0].id").value(review.id().toString()))
                .andExpect(jsonPath("$[0].serviceKind").value("EXCURSION"));

        mockMvc.perform(get("/api/customer/reviews/booking/{reference}/legs", "BKG-NOPE")
                        .header("Authorization", tokenFor(CUSTOMER, Role.CUSTOMER)))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("NOT_FOUND"));
    }

    @Test
    void aForeignReviewIsNotFoundAndBadRatingsAreRejected() throws Exception {
        Review foreign = openReview(UUID.randomUUID());

        mockMvc.perform(as(post("/api/customer/reviews/{id}/submit", foreign.id()), CUSTOMER, Role.CUSTOMER)
                        .contentType(MediaType.APPLICATION_JSON).content(submitBody(false, null)))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("NOT_FOUND"));

        Review mine = openReview(CUSTOMER);
        mockMvc.perform(as(post("/api/customer/reviews/{id}/submit", mine.id()), CUSTOMER, Role.CUSTOMER)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"pointRatings\":{},\"overallRating\":9,\"platformRating\":4}"))
                .andExpect(status().isBadRequest());
    }

    // ── admin ────────────────────────────────────────────────────────────────────

    @Test
    void theAdminModeratesTextAndTheConsentGuardHolds() throws Exception {
        UUID admin = UUID.randomUUID();
        Review noConsent = openReview(CUSTOMER);
        mockMvc.perform(as(post("/api/customer/reviews/{id}/submit", noConsent.id()), CUSTOMER, Role.CUSTOMER)
                        .contentType(MediaType.APPLICATION_JSON).content(submitBody(false, "nice trip")))
                .andExpect(status().isNoContent());

        mockMvc.perform(get("/api/admin/reviews/moderation").header("Authorization", tokenFor(admin, Role.ADMIN)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[?(@.id == '%s')]".formatted(noConsent.id())).exists());

        // approving now REQUIRES the language the admin just read the text in — bodyless is a 400 ...
        mockMvc.perform(as(post("/api/admin/reviews/{id}/text/approve", noConsent.id()), admin, Role.ADMIN))
                .andExpect(status().isBadRequest());
        // ... and so is a language this platform does not speak
        mockMvc.perform(as(post("/api/admin/reviews/{id}/text/approve", noConsent.id()), admin, Role.ADMIN)
                        .contentType(MediaType.APPLICATION_JSON).content("{\"language\":\"xx\"}"))
                .andExpect(status().isBadRequest());

        mockMvc.perform(as(post("/api/admin/reviews/{id}/text/approve", noConsent.id()), admin, Role.ADMIN)
                        .contentType(MediaType.APPLICATION_JSON).content("{\"language\":\"en\"}"))
                .andExpect(status().isNoContent());

        // publishing without the customer's consent is refused by the domain → 409
        mockMvc.perform(as(post("/api/admin/reviews/{id}/publish", noConsent.id()), admin, Role.ADMIN))
                .andExpect(status().isConflict());
    }

    // ── admin ledger & seeding ───────────────────────────────────────────────────

    @Test
    void theLedgerFlagsSeededRowsAndTheSweepTakesOnlyThem() throws Exception {
        UUID admin = UUID.randomUUID();
        Review real = openReview(CUSTOMER);
        reviews.save(com.example.demo.review.internal.domain.ExcursionReview.seed(
                "SEED-" + UUID.randomUUID(), admin, UUID.randomUUID(), "seeded-cruise", null,
                UUID.randomUUID(),
                List.of(new ReviewPointSnapshot(POINT, "guide",
                        new Translated<>(Map.of(Language.ENGLISH, "Guide")), null)),
                Map.of(POINT, 4), 5, 4, Instant.parse("2026-07-01T10:00:00Z")));

        mockMvc.perform(get("/api/admin/reviews").header("Authorization", tokenFor(admin, Role.ADMIN)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.total").value(2))
                .andExpect(jsonPath("$.items[?(@.adminSeeded == true)].excursionSlug")
                        .value(org.hamcrest.Matchers.hasItem("seeded-cruise")))
                .andExpect(jsonPath("$.items[?(@.id == '%s')].adminSeeded".formatted(real.id()))
                        .value(org.hamcrest.Matchers.hasItem(false)))
                // The seeded row carries its frozen points WITH ratings — the ledger shows the
                // breakdown behind the star, not just the totals.
                .andExpect(jsonPath("$.items[?(@.adminSeeded == true)].points[0].slug")
                        .value(org.hamcrest.Matchers.hasItem("guide")))
                .andExpect(jsonPath("$.items[?(@.adminSeeded == true)].points[0].rating")
                        .value(org.hamcrest.Matchers.hasItem(4)))
                // The open row's frozen point rides along too — unrated, so no rating value yet.
                .andExpect(jsonPath("$.items[?(@.id == '%s')].points[0].slug".formatted(real.id()))
                        .value(org.hamcrest.Matchers.hasItem("guide")));

        mockMvc.perform(as(delete("/api/admin/reviews/seed"), admin, Role.ADMIN))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.removed").value(1));

        // The customer's review is untouchable from the sweep.
        mockMvc.perform(get("/api/customer/reviews").header("Authorization", tokenFor(CUSTOMER, Role.CUSTOMER)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[?(@.id == '%s')]".formatted(real.id())).exists());
    }

    @Test
    void theLedgerPagesAndNarrowsByLensExcursionAndDay() throws Exception {
        UUID admin = UUID.randomUUID();
        UUID excursionA = UUID.randomUUID();
        UUID excursionB = UUID.randomUUID();
        seeded(admin, excursionA, "ledger-a", "2026-07-01T10:00:00Z");
        seeded(admin, excursionA, "ledger-a", "2026-07-15T10:00:00Z");
        seeded(admin, excursionA, "ledger-a", "2026-08-01T10:00:00Z");
        seeded(admin, excursionB, "ledger-b", "2026-07-01T10:00:00Z");
        Review customers = openReview(CUSTOMER); // created now — outside every July window below

        // Paging: the page carries its own coordinates and the total counts beyond it.
        mockMvc.perform(as(get("/api/admin/reviews?page=0&size=2"), admin, Role.ADMIN))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items.length()").value(2))
                .andExpect(jsonPath("$.page").value(0))
                .andExpect(jsonPath("$.size").value(2))
                .andExpect(jsonPath("$.total").value(5));

        // The lenses: what an admin made, and what a customer did.
        mockMvc.perform(as(get("/api/admin/reviews?seeded=true"), admin, Role.ADMIN))
                .andExpect(jsonPath("$.total").value(4));
        mockMvc.perform(as(get("/api/admin/reviews?seeded=false"), admin, Role.ADMIN))
                .andExpect(jsonPath("$.total").value(1))
                .andExpect(jsonPath("$.items[0].id").value(customers.id().toString()));

        // One excursion — which also means excursion reviews only.
        mockMvc.perform(as(get("/api/admin/reviews?excursionId=" + excursionA), admin, Role.ADMIN))
                .andExpect(jsonPath("$.total").value(3))
                .andExpect(jsonPath("$.items[*].excursionSlug")
                        .value(org.hamcrest.Matchers.everyItem(org.hamcrest.Matchers.is("ledger-a"))));

        // Days are inclusive at both ends: a row stamped 10:00 on the 'to' day still belongs to it.
        mockMvc.perform(as(get("/api/admin/reviews?from=2026-07-10&to=2026-07-20"), admin, Role.ADMIN))
                .andExpect(jsonPath("$.total").value(1));
        mockMvc.perform(as(get("/api/admin/reviews?excursionId=%s&from=2026-08-01&to=2026-08-01"
                        .formatted(excursionA)), admin, Role.ADMIN))
                .andExpect(jsonPath("$.total").value(1));

        // The chips count the same window, lens by lens — seeded rows are born publicly visible.
        mockMvc.perform(as(get("/api/admin/reviews/counts"), admin, Role.ADMIN))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.total").value(5))
                .andExpect(jsonPath("$.seeded").value(4))
                .andExpect(jsonPath("$.customer").value(1))
                .andExpect(jsonPath("$.pendingText").value(0))
                .andExpect(jsonPath("$.publiclyVisible").value(4));

        mockMvc.perform(as(get("/api/admin/reviews/counts?excursionId=" + excursionB), admin, Role.ADMIN))
                .andExpect(jsonPath("$.total").value(1))
                .andExpect(jsonPath("$.seeded").value(1))
                .andExpect(jsonPath("$.customer").value(0));
    }

    /** One seeded excursion review, stamped on the given instant. */
    private void seeded(UUID admin, UUID excursionId, String slug, String at) {
        reviews.save(com.example.demo.review.internal.domain.ExcursionReview.seed(
                "SEED-" + UUID.randomUUID(), admin, excursionId, slug, null, UUID.randomUUID(),
                List.of(), Map.of(), 5, 4, Instant.parse(at)));
    }

    @Test
    void seedingAnUnknownExcursionIsRefused() throws Exception {
        UUID admin = UUID.randomUUID();
        mockMvc.perform(as(post("/api/admin/reviews/seed"), admin, Role.ADMIN)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"excursionId\":\"%s\",\"count\":5,\"averageRating\":4.5}"
                                .formatted(UUID.randomUUID())))
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.code").value("REFUSED"));
    }

    // ── public ───────────────────────────────────────────────────────────────────

    @Test
    void thePublicSurfaceServesOnlyFullyGatedReviewsWithoutOwnerIds() throws Exception {
        UUID admin = UUID.randomUUID();
        Review consented = openReview(CUSTOMER);
        mockMvc.perform(as(post("/api/customer/reviews/{id}/submit", consented.id()), CUSTOMER, Role.CUSTOMER)
                        .contentType(MediaType.APPLICATION_JSON).content(submitBody(true, null)))
                .andExpect(status().isNoContent());
        mockMvc.perform(as(post("/api/admin/reviews/{id}/publish", consented.id()), admin, Role.ADMIN))
                .andExpect(status().isNoContent());

        mockMvc.perform(get("/api/public/reviews"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].id").value(consented.id().toString()))
                .andExpect(jsonPath("$[0].overallRating").value(5))
                .andExpect(jsonPath("$[0].ownerId").doesNotExist());

        mockMvc.perform(get("/api/public/reviews/stats/excursions/{id}", consented.serviceId()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.count").value(1))
                .andExpect(jsonPath("$.average").value(5.0));

        mockMvc.perform(get("/api/public/reviews/stats/website"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.count").value(1));
    }

    @Test
    void theSurfacesAreRoleGated() throws Exception {
        mockMvc.perform(get("/api/customer/reviews")).andExpect(status().isUnauthorized());
        mockMvc.perform(get("/api/admin/reviews/moderation")).andExpect(status().isUnauthorized());
        mockMvc.perform(get("/api/admin/reviews/moderation")
                        .header("Authorization", tokenFor(CUSTOMER, Role.CUSTOMER)))
                .andExpect(status().isForbidden());
    }

    // ── the homepage testimonials ────────────────────────────────────────────────

    @Autowired
    com.example.demo.review.internal.queries.HomepageTestimonials testimonials;

    @Test
    void testimonialsServeGatedQuotesWithTheSubmittedWideBadge() throws Exception {
        UUID admin = UUID.randomUUID();
        // A fully gated review whose author consented to their name; text approved as English.
        Review consented = openReview(CUSTOMER);
        mockMvc.perform(as(post("/api/customer/reviews/{id}/submit", consented.id()), CUSTOMER, Role.CUSTOMER)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"pointRatings":{},"overallRating":5,"comment":"Magical day",
                                 "platformRating":4,"websiteComment":"Easy booking",
                                 "consentToPublish":true,"showName":true}"""))
                .andExpect(status().isNoContent());
        mockMvc.perform(as(post("/api/admin/reviews/{id}/text/approve", consented.id()), admin, Role.ADMIN)
                        .contentType(MediaType.APPLICATION_JSON).content("{\"language\":\"en\"}"))
                .andExpect(status().isNoContent());
        mockMvc.perform(as(post("/api/admin/reviews/{id}/publish", consented.id()), admin, Role.ADMIN))
                .andExpect(status().isNoContent());
        // A submitted-but-unpublished review: counts into the badge, never quoted.
        Review ungated = openReview(UUID.randomUUID());
        ungated.submit(Map.of(), 3, null, 3, null, false, false);
        reviews.save(ungated);

        // The snapshot is a singleton with a 24h TTL — drop it so this test's data is what gets built,
        // and again afterwards so a snapshot of rolled-back rows never leaks into another test.
        testimonials.evict();
        try {
            mockMvc.perform(get("/api/public/reviews/testimonials"))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.reviewCount").value(2))
                    .andExpect(jsonPath("$.quotes.length()").value(2))
                    .andExpect(jsonPath("$.quotes[0].kind").value("EXCURSION"))
                    .andExpect(jsonPath("$.quotes[0].text").value("Magical day"))
                    .andExpect(jsonPath("$.quotes[0].rating").value(5))
                    .andExpect(jsonPath("$.quotes[0].language").value("en"))
                    // showName was given, but this owner has no iam account — the name resolves to
                    // nothing and the quote stays Anonymous. The formatting itself is unit-tested.
                    .andExpect(jsonPath("$.quotes[0].authorName").value(org.hamcrest.Matchers.nullValue()))
                    .andExpect(jsonPath("$.quotes[1].kind").value("WEBSITE"))
                    .andExpect(jsonPath("$.quotes[1].text").value("Easy booking"))
                    .andExpect(jsonPath("$.quotes[1].rating").value(4))
                    .andExpect(jsonPath("$.quotes[1].excursionSlug").value(org.hamcrest.Matchers.nullValue()));
        } finally {
            testimonials.evict();
        }

        // The choice itself persisted — the customer's own view reads it back.
        mockMvc.perform(get("/api/customer/reviews").header("Authorization", tokenFor(CUSTOMER, Role.CUSTOMER)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[?(@.id == '%s')].showName".formatted(consented.id()))
                        .value(org.hamcrest.Matchers.hasItem(true)));
    }

    @Test
    void testimonialsWithNothingEligibleAnswerEmptyNotError() throws Exception {
        testimonials.evict();
        try {
            mockMvc.perform(get("/api/public/reviews/testimonials"))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.quotes.length()").value(0));
        } finally {
            testimonials.evict();
        }
    }
}
