package com.example.demo.customer.internal.queries;

import static org.assertj.core.api.Assertions.assertThat;
import static org.jooq.impl.DSL.field;
import static org.jooq.impl.DSL.table;

import com.example.demo.customer.ContactChannel;
import com.example.demo.customer.MessageCategory;
import com.example.demo.customer.internal.domain.profile.ConsentSource;
import com.example.demo.customer.internal.domain.profile.MarketingState;
import com.example.demo.customer.internal.domain.profile.SkillLevel;
import com.example.demo.customer.internal.domain.profile.TravelActivity;
import com.example.demo.customer.internal.queries.views.CustomerRow;
import com.example.demo.iam.SignupSource;
import com.example.demo.shared.Page;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.UUID;
import org.jooq.DSLContext;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.transaction.annotation.Transactional;

/**
 * The admin customer search against a real Postgres (Testcontainers). Transactional — the seeded rows are
 * visible within the test and rolled back after.
 *
 * <p>The filters worth testing are the <strong>derived</strong> ones, because those are the ones where the SQL
 * restates a rule the domain owns and could get wrong: the consent gate on a marketing category, the
 * same-as-phone rule behind {@code hasWhatsapp}, the comma-separated channel ranking behind {@code allowsChannel}
 * and {@code preferredChannel}, and the three-valued marketing state. A plain column equality cannot really be
 * broken; those can.
 */
@SpringBootTest
@Transactional
class AdminCustomerQueriesIntegrationTest {

    @Autowired
    DSLContext dsl;

    @Autowired
    AdminCustomerQueries queries;

    private static final OffsetDateTime NOW = OffsetDateTime.now(ZoneOffset.UTC);

    private final UUID ada = UUID.randomUUID();
    private final UUID grace = UUID.randomUUID();
    private final UUID alan = UUID.randomUUID();
    private final UUID katherine = UUID.randomUUID();

    @Test
    void readsProfileUpdateTimeWithoutLosingTheTimeOfDay() {
        dsl.execute("update customer_profiles set updated_at = '2026-09-01T12:34:56.123456Z' where user_id = ?", ada);
        assertThat(queries.byId(ada).orElseThrow().updatedAt())
                .isEqualTo(java.time.Instant.parse("2026-09-01T12:34:56.123456Z"));
    }

    /**
     * Four customers, each carrying one of the states the derived filters have to tell apart.
     *
     * <ul>
     *   <li><strong>Ada</strong> — verified standing consent, WhatsApp on her phone, ranks it first, advanced
     *       diver, promotions genuinely on.</li>
     *   <li><strong>Grace</strong> — a standing consent imported from legacy data (honoured, unverified), no
     *       phone at all, and quiet long enough to be dormant.</li>
     *   <li><strong>Alan</strong> — consent given and then withdrawn, with {@code comm_promotions} still true in
     *       the column: the row that proves the gate is applied rather than trusted.</li>
     *   <li><strong>Katherine</strong> — never asked, single name, no channel ranking stored at all, and the
     *       least complete profile.</li>
     * </ul>
     */
    @BeforeEach
    void seed() {
        // These assertions are about the whole result of a search, so the four seeded customers have to be the
        // only ones there. Sibling tests in this module commit profiles of their own; clearing the table inside
        // this test's transaction hides them from these queries and is undone by the rollback.
        dsl.deleteFrom(table("customer_profiles")).execute();

        insert(ada, "ada@example.com", "Ada", "Lovelace", SignupSource.EMAIL,
                "+201000000001", true, null,
                "WHATSAPP,EMAIL", true, true,
                NOW.minusDays(400), ConsentSource.REGISTRATION, null,
                SkillLevel.ADVANCED, "no nuts",
                "GB", LocalDate.now().minusYears(36), "ENGLISH", "EUR",
                NOW.minusHours(1), NOW.minusDays(730));

        insert(grace, "grace@example.com", "Grace", "Hopper", SignupSource.GOOGLE,
                null, false, null,
                "EMAIL", false, false,
                NOW.minusDays(900), ConsentSource.LEGACY_IMPORT, null,
                SkillLevel.NONE, null,
                "US", LocalDate.now().minusYears(56), "ENGLISH", null,
                NOW.minusDays(300), NOW.minusDays(1095));

        // promotions left true in the column while the consent is withdrawn — the value object must silence it
        insert(alan, "alan@example.com", "Alan", "Turing", SignupSource.EMAIL,
                "+201000000003", false, "+201999999999",
                "SMS,EMAIL,PHONE", true, true,
                NOW.minusDays(100), ConsentSource.CHECKOUT, NOW.minusDays(50),
                SkillLevel.NONE, null,
                "GB", null, "GERMAN", "USD",
                NOW.minusDays(10), NOW.minusDays(365));

        insert(katherine, "kat@example.com", "Katherine", null, SignupSource.FACEBOOK,
                null, false, null,
                null, false, false,
                null, null, null,
                SkillLevel.NONE, null,
                null, null, null, null,
                NOW.minusDays(5), NOW.minusDays(30));
    }

    // ── the derived filters ─────────────────────────────────────────────────────────────────────────

    @Test
    void marketingStateSeparatesNeverAskedFromUnsubscribed() {
        assertThat(ids(search(builder -> builder.marketing(MarketingState.GRANTED))))
                .containsExactlyInAnyOrder(ada, grace);
        assertThat(ids(search(builder -> builder.marketing(MarketingState.WITHDRAWN))))
                .containsExactly(alan);
        assertThat(ids(search(builder -> builder.marketing(MarketingState.NEVER_GIVEN))))
                .containsExactly(katherine);
    }

    @Test
    void verifiedConsentExcludesTheLegacyImport() {
        assertThat(ids(search(builder -> builder.consentVerified(true)))).containsExactly(ada);
        // the negation must catch the never-asked and the withdrawn too, not only the imported one
        assertThat(ids(search(builder -> builder.consentVerified(false))))
                .containsExactlyInAnyOrder(grace, alan, katherine);
    }

    @Test
    void marketingCategoryIsGatedOnAStandingConsent() {
        // Alan's comm_promotions column is true; his consent is withdrawn, so he must not appear
        assertThat(ids(search(builder -> builder.allowsCategory(MessageCategory.PROMOTIONS))))
                .containsExactly(ada);
    }

    @Test
    void bookingUpdatesReachEveryone() {
        assertThat(ids(search(builder -> builder.allowsCategory(MessageCategory.BOOKING_UPDATES))))
                .containsExactlyInAnyOrder(ada, grace, alan, katherine);
    }

    @Test
    void channelRankingIsReadAsMembershipAndAsOrder() {
        assertThat(ids(search(builder -> builder.allowsChannel(ContactChannel.WHATSAPP)))).containsExactly(ada);
        assertThat(ids(search(builder -> builder.allowsChannel(ContactChannel.PHONE)))).containsExactly(alan);

        assertThat(ids(search(builder -> builder.preferredChannel(ContactChannel.WHATSAPP)))).containsExactly(ada);
        assertThat(ids(search(builder -> builder.preferredChannel(ContactChannel.SMS)))).containsExactly(alan);
        // Katherine has no stored ranking at all and must still read as email-first
        assertThat(ids(search(builder -> builder.preferredChannel(ContactChannel.EMAIL))))
                .containsExactlyInAnyOrder(grace, katherine);
    }

    @Test
    void whatsappFollowsTheSameAsPhoneRule() {
        // Ada's number is her phone; Alan's is a separate one — both are reachable
        assertThat(ids(search(builder -> builder.hasWhatsapp(true)))).containsExactlyInAnyOrder(ada, alan);
        assertThat(ids(search(builder -> builder.hasWhatsapp(false))))
                .containsExactlyInAnyOrder(grace, katherine);
    }

    @Test
    void skillFiltersOneActivityAtOrAboveALevel() {
        assertThat(ids(search(builder -> builder.skill(TravelActivity.DIVING, SkillLevel.INTERMEDIATE))))
                .containsExactly(ada);
        assertThat(ids(search(builder -> builder.skill(TravelActivity.SURFING, SkillLevel.BEGINNER)))).isEmpty();
    }

    @Test
    void ageWindowExcludesCustomersWithNoBirthdate() {
        assertThat(ids(search(builder -> builder.age(30, 40)))).containsExactly(ada);
        // Alan and Katherine have no birthdate: an unknown age is not a young one
        assertThat(ids(search(builder -> builder.age(0, 200)))).containsExactlyInAnyOrder(ada, grace);
    }

    @Test
    void inactiveForDaysFindsTheQuietOnes() {
        assertThat(ids(search(builder -> builder.inactiveForDays(180)))).containsExactly(grace);
    }

    @Test
    void freeTextSearchesNameEmailAndPhone() {
        assertThat(ids(search(builder -> builder.query("lovelace")))).containsExactly(ada);
        assertThat(ids(search(builder -> builder.query("GRACE@EXAMPLE")))).containsExactly(grace);
        assertThat(ids(search(builder -> builder.query("201999999999")))).containsExactly(alan);
    }

    @Test
    void notesFilterFindsTheGuestsASupplierMustBeBriefedOn() {
        assertThat(ids(search(builder -> builder.hasDietaryNotes(true)))).containsExactly(ada);
    }

    // ── sorting and paging ──────────────────────────────────────────────────────────────────────────

    @Test
    void defaultSortIsMostRecentlySeenFirst() {
        assertThat(ids(search(builder -> builder))).containsExactly(ada, katherine, alan, grace);
    }

    @Test
    void completenessSortLeadsWithTheProfilesWorthChasing() {
        // Katherine has no surname, phone, nationality, birthdate or language
        assertThat(ids(search(builder -> builder.sort(AdminCustomerSearch.Sort.COMPLETENESS_ASC))))
                .startsWith(katherine);
    }

    @Test
    void pagingReportsTheTotalAcrossAllPages() {
        Page<CustomerRow> first = search(builder -> builder.page(0, 2));
        assertThat(first.items()).hasSize(2);
        assertThat(first.total()).isEqualTo(4);
        assertThat(first.size()).isEqualTo(2);

        Page<CustomerRow> second = search(builder -> builder.page(1, 2));
        assertThat(ids(second)).doesNotContainAnyElementsOf(ids(first));
    }

    // ── the projection ──────────────────────────────────────────────────────────────────────────────

    @Test
    void theRowRebuildsItsValueObjectsAndReAppliesTheirInvariants() {
        CustomerRow row = queries.byId(alan).orElseThrow();

        assertThat(row.displayName()).isEqualTo("Alan Turing");
        assertThat(row.contact().whatsapp()).isEqualTo("+201999999999");
        assertThat(row.communications().channels())
                .containsExactly(ContactChannel.SMS, ContactChannel.EMAIL, ContactChannel.PHONE);
        // the column says true; the withdrawn consent must win
        assertThat(row.communications().allows(MessageCategory.PROMOTIONS)).isFalse();
        assertThat(row.communications().allows(MessageCategory.BOOKING_UPDATES)).isTrue();
        assertThat(row.communications().marketingConsent().standing()).isFalse();
    }

    @Test
    void aCustomerWithNoStoredRankingStillReadsAsEmailFirst() {
        CustomerRow row = queries.byId(katherine).orElseThrow();

        assertThat(row.displayName()).isEqualTo("Katherine");
        assertThat(row.communications().preferredChannel()).isEqualTo(ContactChannel.EMAIL);
        assertThat(row.communications().marketingConsent().standing()).isFalse();
        assertThat(row.contact().hasPhone()).isFalse();
    }

    @Test
    void anUnknownIdIsAnEmptyAnswerRatherThanAnError() {
        assertThat(queries.byId(UUID.randomUUID())).isEmpty();
    }

    // ── helpers ─────────────────────────────────────────────────────────────────────────────────────

    private Page<CustomerRow> search(java.util.function.UnaryOperator<AdminCustomerSearch.Builder> criteria) {
        return queries.search(criteria.apply(AdminCustomerSearch.builder()).build());
    }

    private static List<UUID> ids(Page<CustomerRow> page) {
        return page.items().stream().map(CustomerRow::userId).toList();
    }

    @SuppressWarnings("checkstyle:ParameterNumber")
    private void insert(UUID id, String email, String firstName, String lastName, SignupSource signupSource,
            String phone, boolean whatsappSameAsPhone, String whatsappNumber,
            String channels, boolean tripReminders, boolean promotions,
            OffsetDateTime consentAt, ConsentSource consentSource, OffsetDateTime consentWithdrawnAt,
            SkillLevel diveLevel, String dietaryNotes,
            String nationality, LocalDate birthdate, String language, String currency,
            OffsetDateTime lastActiveAt, OffsetDateTime createdAt) {
        dsl.insertInto(table("customer_profiles"))
                .set(field("user_id"), id)
                .set(field("version"), 0L)
                .set(field("email"), email)
                .set(field("first_name"), firstName)
                .set(field("last_name"), lastName)
                .set(field("signup_source"), signupSource.name())
                .set(field("phone"), phone)
                .set(field("whatsapp_same_as_phone"), whatsappSameAsPhone)
                .set(field("whatsapp_number"), whatsappNumber)
                .set(field("comm_channels"), channels)
                .set(field("comm_booking_updates"), true)
                .set(field("comm_trip_reminders"), tripReminders)
                .set(field("comm_review_requests"), true)
                .set(field("comm_promotions"), promotions)
                .set(field("comm_newsletter"), false)
                .set(field("comm_abandoned_cart"), false)
                .set(field("marketing_consent_at"), consentAt)
                .set(field("marketing_consent_source"), consentSource == null ? null : consentSource.name())
                .set(field("marketing_consent_withdrawn_at"), consentWithdrawnAt)
                .set(field("dive_level"), diveLevel.name())
                .set(field("kitesurf_level"), SkillLevel.NONE.name())
                .set(field("surf_level"), SkillLevel.NONE.name())
                .set(field("freediving_level"), SkillLevel.NONE.name())
                .set(field("dietary_notes"), dietaryNotes)
                .set(field("nationality"), nationality)
                .set(field("birthdate"), birthdate)
                .set(field("preferred_language"), language)
                .set(field("preferred_currency"), currency)
                .set(field("last_active_at"), lastActiveAt)
                .set(field("created_at"), createdAt)
                .set(field("updated_at"), createdAt)
                .execute();
    }
}
