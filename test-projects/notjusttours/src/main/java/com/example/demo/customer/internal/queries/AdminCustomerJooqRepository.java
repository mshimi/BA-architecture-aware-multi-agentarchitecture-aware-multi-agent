package com.example.demo.customer.internal.queries;

import com.example.demo.customer.ContactChannel;
import com.example.demo.customer.MessageCategory;
import com.example.demo.customer.internal.domain.profile.CommunicationPreferences;
import com.example.demo.customer.internal.domain.profile.ConsentSource;
import com.example.demo.customer.internal.domain.profile.ContactChannelsConverter;
import com.example.demo.customer.internal.domain.profile.ContactDetails;
import com.example.demo.customer.internal.domain.profile.MarketingConsent;
import com.example.demo.customer.internal.domain.profile.SkillLevel;
import com.example.demo.customer.internal.domain.profile.TravelActivity;
import com.example.demo.customer.internal.domain.profile.TravelPreferences;
import com.example.demo.customer.internal.queries.views.CustomerRow;
import com.example.demo.iam.SignupSource;
import com.example.demo.language.Language;
import com.example.demo.shared.Page;
import com.example.demo.shared.domain.money.Currency;
import java.time.Instant;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;
import org.jooq.DSLContext;
import org.jooq.Record;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;

/**
 * The admin read side over the {@code customer_profiles} table: the back-office customer search, filtered,
 * sorted and paged with a total, plus the single-customer lookup the detail screen loads.
 *
 * <p>Plain-SQL jOOQ like {@code AdminBookingJooqRepository} — the customer table is outside the jOOQ code-gen,
 * which only covers the catalog schema. Conditions are assembled as SQL fragments with their bind values in
 * order, so the count and the page query always run the exact same predicate and a page total can never
 * disagree with the page it describes.
 *
 * <p><strong>Filtering happens here, not in memory.</strong> A customer table grows without bound — unlike the
 * single-row aggregates elsewhere in this codebase that are small enough to load and sort in Java — so every
 * criterion has to reach SQL or the paging is a lie. That is why the derived filters are expressed as SQL
 * predicates rather than as calls into the domain objects that define them:
 * <ul>
 *   <li>{@code marketing} reads the two consent timestamps the way {@code MarketingState.of} does.</li>
 *   <li>{@code hasWhatsapp} applies the same-as-phone rule {@code ContactDetails.whatsapp()} applies.</li>
 *   <li>{@code allowsCategory} ANDs the marketing categories with a standing consent, exactly as
 *       {@code CommunicationPreferences} does when it rejects a flag the consent cannot support.</li>
 *   <li>{@code allowsChannel} / {@code preferredChannel} read the comma-separated {@code comm_channels} column
 *       the {@link ContactChannelsConverter} writes — membership for the first, leading element for the second.</li>
 * </ul>
 * That is real duplication of domain rules, and it is the honest cost of paging in the database. It is bounded
 * deliberately: SQL <em>selects</em> the rows, and every value a screen renders is derived in Java from the
 * rebuilt value objects. A drift here therefore shows up as a row missing from a filtered list — visible, and
 * never as a customer being told something untrue about their own consent.
 *
 * <p>Every sort ends in {@code user_id} so paging is deterministic: without a total order, rows on a tie can
 * repeat on one page and vanish from the next.
 */
@Repository
@Transactional(readOnly = true)
class AdminCustomerJooqRepository {

    private static final ContactChannelsConverter CHANNELS = new ContactChannelsConverter();

    /** A marketing consent that was given and not taken back — the gate every marketing category sits behind. */
    private static final String STANDING =
            "(p.marketing_consent_at is not null and p.marketing_consent_withdrawn_at is null)";

    /** A standing consent that rests on evidence — mirrors {@code MarketingConsent.verified()}. */
    private static final String VERIFIED = "(" + STANDING
            + " and p.marketing_consent_source is not null and p.marketing_consent_source <> 'LEGACY_IMPORT')";

    /**
     * How many of the chased-for fields are filled in. <strong>Mirrors {@code AdminCustomerMapper}'s
     * completeness field list</strong> — the two must be changed together. The mapper owns the definition (it
     * also produces the "what is missing" list); this expression exists only so the database can order by it
     * without loading every row. A drift costs a slightly wrong sort order, never a wrong number on a screen:
     * the percentage a client sees is always the mapper's.
     */
    private static final String COMPLETENESS = """
            ((case when p.first_name is not null then 1 else 0 end)
             + (case when p.last_name is not null then 1 else 0 end)
             + (case when p.email is not null then 1 else 0 end)
             + (case when p.phone is not null then 1 else 0 end)
             + (case when p.nationality is not null then 1 else 0 end)
             + (case when p.birthdate is not null then 1 else 0 end)
             + (case when p.preferred_language is not null then 1 else 0 end))""";

    private final DSLContext dsl;

    AdminCustomerJooqRepository(DSLContext dsl) {
        this.dsl = dsl;
    }

    /** Customers matching the search, in the requested order, with the total across all pages. */
    Page<CustomerRow> search(AdminCustomerSearch search) {
        Predicate predicate = predicate(search);
        long total = count(predicate);
        List<CustomerRow> items = dsl
                .fetch("select p.* from customer_profiles p where " + predicate.sql()
                        + " order by " + orderBy(search.sort()) + " limit ? offset ?",
                        predicate.bindsWith(search.size(), search.offset()))
                .map(AdminCustomerJooqRepository::toRow);
        return new Page<>(items, search.page(), search.size(), total);
    }

    /** One customer by account id, or empty when there is no profile for it. */
    Optional<CustomerRow> byId(UUID userId) {
        return dsl.fetch("select p.* from customer_profiles p where p.user_id = ?", userId)
                .map(AdminCustomerJooqRepository::toRow)
                .stream()
                .findFirst();
    }

    private long count(Predicate predicate) {
        Long total = dsl.fetchOne("select count(*) from customer_profiles p where " + predicate.sql(),
                predicate.binds()).get(0, Long.class);
        return total == null ? 0 : total;
    }

    // ── the criteria ────────────────────────────────────────────────────────────────────────────────

    private static Predicate predicate(AdminCustomerSearch search) {
        Predicate p = new Predicate();

        // The single search box: name, address or number, all case-insensitively. The separate WhatsApp number is
        // searched too — support pastes whichever number a customer wrote from, and a customer who keeps WhatsApp
        // on a different SIM would otherwise be unfindable by the only number the agency has ever seen.
        if (search.query() != null) {
            String like = "%" + search.query().toLowerCase(java.util.Locale.ROOT) + "%";
            p.add("(lower(coalesce(p.first_name,'') || ' ' || coalesce(p.last_name,'')) like ?"
                    + " or lower(coalesce(p.email,'')) like ?"
                    + " or lower(coalesce(p.phone,'')) like ?"
                    + " or lower(coalesce(p.whatsapp_number,'')) like ?)", like, like, like, like);
        }
        if (search.email() != null) {
            p.add("lower(p.email) = lower(?)", search.email());
        }
        if (search.phone() != null) {
            p.add("p.phone like ?", "%" + search.phone() + "%");
        }
        p.eq("p.nationality", search.nationality());
        p.eq("p.signup_source", name(search.signupSource()));
        p.eq("p.preferred_language", name(search.language()));
        p.eq("p.preferred_currency", name(search.currency()));

        marketing(p, search);
        reachability(p, search);
        skill(p, search);
        notes(p, search);
        windows(p, search);
        return p;
    }

    /** Where the consent stands, what captured it, and whether it rests on evidence. */
    private static void marketing(Predicate p, AdminCustomerSearch search) {
        if (search.marketing() != null) {
            p.raw(switch (search.marketing()) {
                case NEVER_GIVEN -> "p.marketing_consent_at is null";
                case GRANTED -> STANDING;
                case WITHDRAWN -> "p.marketing_consent_withdrawn_at is not null";
            });
        }
        p.eq("p.marketing_consent_source", name(search.consentSource()));
        if (search.consentVerified() != null) {
            // every branch of VERIFIED short-circuits on a null column, so the negation is safe from three-valued
            // logic: an absent consent evaluates false, not unknown, and therefore matches "not verified"
            p.raw(search.consentVerified() ? VERIFIED : "not " + VERIFIED);
        }
    }

    /** What may be sent, on what, and whether there is anything to send it to. */
    private static void reachability(Predicate p, AdminCustomerSearch search) {
        MessageCategory category = search.allowsCategory();
        if (category != null) {
            switch (category) {
                // cannot be switched off — the agency performing the contract, so every customer allows it
                case BOOKING_UPDATES -> { }
                case TRIP_REMINDERS -> p.raw("p.comm_trip_reminders is true");
                case REVIEW_REQUESTS -> p.raw("p.comm_review_requests is true");
                case PROMOTIONS -> p.raw("p.comm_promotions is true and " + STANDING);
                case NEWSLETTER -> p.raw("p.comm_newsletter is true and " + STANDING);
                case ABANDONED_CART -> p.raw("p.comm_abandoned_cart is true and " + STANDING);
            }
        }
        if (search.allowsChannel() != null) {
            // comm_channels is the converter's comma-separated ranking; wrap both sides so the match is whole-element
            p.add("(',' || coalesce(p.comm_channels, 'EMAIL') || ',') like ?",
                    "%," + search.allowsChannel().name() + ",%");
        }
        if (search.preferredChannel() != null) {
            p.add("split_part(coalesce(p.comm_channels, 'EMAIL'), ',', 1) = ?", search.preferredChannel().name());
        }
        if (search.hasPhone() != null) {
            p.raw(search.hasPhone() ? "p.phone is not null" : "p.phone is null");
        }
        if (search.hasWhatsapp() != null) {
            // the same-as-phone rule ContactDetails.whatsapp() applies: their phone, unless a separate number
            String reachable = "((p.whatsapp_same_as_phone is true and p.phone is not null)"
                    + " or p.whatsapp_number is not null)";
            p.raw(search.hasWhatsapp() ? reachable : "not " + reachable);
        }
    }

    /** One activity at or above a declared level. */
    private static void skill(Predicate p, AdminCustomerSearch search) {
        TravelActivity activity = search.activity();
        SkillLevel minimum = search.minSkillLevel();
        if (activity == null || minimum == null) {
            return;
        }
        List<Object> levels = Arrays.stream(SkillLevel.values())
                .filter(level -> level != SkillLevel.NONE && level.ordinal() >= minimum.ordinal())
                .map(level -> (Object) level.name())
                .toList();
        if (levels.isEmpty()) {
            return;
        }
        String placeholders = String.join(",", java.util.Collections.nCopies(levels.size(), "?"));
        p.add(column(activity) + " in (" + placeholders + ")", levels.toArray());
    }

    private static String column(TravelActivity activity) {
        return switch (activity) {
            case DIVING -> "p.dive_level";
            case KITESURFING -> "p.kitesurf_level";
            case SURFING -> "p.surf_level";
            case FREEDIVING -> "p.freediving_level";
        };
    }

    /** The free text a supplier has to be briefed on. */
    private static void notes(Predicate p, AdminCustomerSearch search) {
        if (search.hasDietaryNotes() != null) {
            p.raw("p.dietary_notes is " + (search.hasDietaryNotes() ? "not null" : "null"));
        }
        if (search.hasAccessibilityNotes() != null) {
            p.raw("p.accessibility_notes is " + (search.hasAccessibilityNotes() ? "not null" : "null"));
        }
    }

    /**
     * The day and age windows.
     *
     * <p>The age bounds are turned into birthdate bounds <strong>in Java</strong> rather than with SQL interval
     * arithmetic — one clock, one leap-year rule, and a bind the database does not have to reason about. A
     * customer with no birthdate matches neither bound, because a null never satisfies a comparison: an unknown
     * age is not a young one.
     */
    private static void windows(Predicate p, AdminCustomerSearch search) {
        // created_at / last_active_at are instants; the filters are whole UTC days, so the upper bound is
        // exclusive-next-day — the same convention the admin booking search uses
        if (search.registeredFrom() != null) {
            p.add("p.created_at >= ?::date", search.registeredFrom().toString());
        }
        if (search.registeredTo() != null) {
            p.add("p.created_at < (?::date + interval '1 day')", search.registeredTo().toString());
        }
        if (search.lastActiveFrom() != null) {
            p.add("p.last_active_at >= ?::date", search.lastActiveFrom().toString());
        }
        if (search.lastActiveTo() != null) {
            p.add("p.last_active_at < (?::date + interval '1 day')", search.lastActiveTo().toString());
        }
        if (search.inactiveForDays() != null) {
            OffsetDateTime cutoff = OffsetDateTime.ofInstant(
                    Instant.now().minus(java.time.Duration.ofDays(search.inactiveForDays())), ZoneOffset.UTC);
            // cast the bind: plain-SQL jOOQ hands an OffsetDateTime to the driver as text, and Postgres will not
            // compare timestamptz to varchar. A profile that never recorded activity counts as quiet.
            p.add("(p.last_active_at is null or p.last_active_at < ?::timestamptz)", cutoff.toString());
        }
        LocalDate today = LocalDate.now();
        if (search.ageFrom() != null) {
            p.add("p.birthdate <= ?::date", today.minusYears(search.ageFrom()).toString());
        }
        if (search.ageTo() != null) {
            p.add("p.birthdate > ?::date", today.minusYears(search.ageTo() + 1L).toString());
        }
    }

    /** Every order ends in {@code user_id}: without a total order, paging repeats and skips rows on a tie. */
    private static String orderBy(AdminCustomerSearch.Sort sort) {
        String order = switch (sort) {
            case LAST_ACTIVE_DESC -> "p.last_active_at desc nulls last, p.created_at desc nulls last";
            case REGISTERED_DESC -> "p.created_at desc nulls last";
            case REGISTERED_ASC -> "p.created_at asc nulls last";
            case NAME_ASC -> "lower(nullif(trim(coalesce(p.first_name,'') || ' ' || coalesce(p.last_name,'')), ''))"
                    + " asc nulls last, lower(p.email) asc nulls last";
            case EMAIL_ASC -> "lower(p.email) asc nulls last";
            case COMPLETENESS_ASC -> COMPLETENESS + " asc, p.created_at desc nulls last";
        };
        return order + ", p.user_id asc";
    }

    // ── the projection ──────────────────────────────────────────────────────────────────────────────

    /**
     * The row with its three value objects rebuilt — see {@link CustomerRow} on why they are rebuilt rather than
     * carried as loose columns.
     */
    private static CustomerRow toRow(Record r) {
        return new CustomerRow(
                r.get("user_id", UUID.class),
                r.get("email", String.class),
                r.get("first_name", String.class),
                r.get("last_name", String.class),
                enumOf(r.get("signup_source", String.class), SignupSource.class),
                contact(r),
                communications(r),
                travel(r),
                r.get("nationality", String.class),
                r.get("birthdate", LocalDate.class),
                enumOf(r.get("preferred_language", String.class), Language.class),
                enumOf(r.get("preferred_currency", String.class), Currency.class),
                instant(r.get("last_active_at", OffsetDateTime.class)),
                instant(r.get("created_at", OffsetDateTime.class)),
                instant(r.get("updated_at", OffsetDateTime.class)));
    }

    private static ContactDetails contact(Record r) {
        return new ContactDetails(
                r.get("phone", String.class),
                Boolean.TRUE.equals(r.get("whatsapp_same_as_phone", Boolean.class)),
                r.get("whatsapp_number", String.class));
    }

    /**
     * The preferences with their invariants re-applied — booking updates forced on, marketing categories
     * silenced unless the consent behind them is standing.
     */
    private static CommunicationPreferences communications(Record r) {
        return new CommunicationPreferences(
                true,
                Boolean.TRUE.equals(r.get("comm_trip_reminders", Boolean.class)),
                Boolean.TRUE.equals(r.get("comm_review_requests", Boolean.class)),
                Boolean.TRUE.equals(r.get("comm_promotions", Boolean.class)),
                Boolean.TRUE.equals(r.get("comm_newsletter", Boolean.class)),
                Boolean.TRUE.equals(r.get("comm_abandoned_cart", Boolean.class)),
                CHANNELS.convertToEntityAttribute(r.get("comm_channels", String.class)),
                consent(r));
    }

    /**
     * The consent record, defensively.
     *
     * <p>{@link MarketingConsent} refuses a source or a withdrawal with no moment behind it — correct for a
     * write, fatal for a read: one malformed row would throw and take the whole page with it. A record with no
     * {@code givenAt} is therefore read as "no consent", which is what it means anyway.
     */
    private static MarketingConsent consent(Record r) {
        Instant givenAt = instant(r.get("marketing_consent_at", OffsetDateTime.class));
        if (givenAt == null) {
            return MarketingConsent.none();
        }
        Instant withdrawnAt = instant(r.get("marketing_consent_withdrawn_at", OffsetDateTime.class));
        if (withdrawnAt != null && withdrawnAt.isBefore(givenAt)) {
            withdrawnAt = givenAt; // impossible to write through the aggregate; do not fail the page over it
        }
        return new MarketingConsent(givenAt, enumOf(r.get("marketing_consent_source", String.class),
                ConsentSource.class), withdrawnAt);
    }

    private static TravelPreferences travel(Record r) {
        return new TravelPreferences(
                enumOf(r.get("dive_level", String.class), SkillLevel.class),
                enumOf(r.get("kitesurf_level", String.class), SkillLevel.class),
                enumOf(r.get("surf_level", String.class), SkillLevel.class),
                enumOf(r.get("freediving_level", String.class), SkillLevel.class),
                r.get("dietary_notes", String.class),
                r.get("accessibility_notes", String.class));
    }

    /** A stored code, or null when the enum no longer has it — a retired constant must not break a read. */
    private static <E extends Enum<E>> E enumOf(String code, Class<E> type) {
        if (code == null || code.isBlank()) {
            return null;
        }
        try {
            return Enum.valueOf(type, code.trim());
        } catch (IllegalArgumentException retired) {
            return null;
        }
    }

    private static String name(Enum<?> value) {
        return value == null ? null : value.name();
    }

    private static Instant instant(OffsetDateTime value) {
        return value == null ? null : value.toInstant();
    }

    /**
     * A WHERE clause built as SQL fragments with their bind values in declaration order — the count and the page
     * query bind the same list, so they can never drift apart.
     */
    private static final class Predicate {

        private final List<String> fragments = new ArrayList<>();
        private final List<Object> binds = new ArrayList<>();

        /** A fragment and the binds its placeholders consume, in order. */
        void add(String fragment, Object... values) {
            fragments.add(fragment);
            binds.addAll(Arrays.asList(values));
        }

        /** A fragment with no placeholders — a criterion expressed entirely in SQL. */
        void raw(String fragment) {
            fragments.add(fragment);
        }

        /** A plain equality, skipped entirely when the criterion is absent. */
        void eq(String column, Object value) {
            if (value != null) {
                add(column + " = ?", value);
            }
        }

        String sql() {
            return fragments.isEmpty() ? "true" : String.join(" and ", fragments);
        }

        Object[] binds() {
            return binds.toArray();
        }

        /** The criteria binds followed by the paging ones, in the order the SQL names them. */
        Object[] bindsWith(Object... trailing) {
            List<Object> all = new ArrayList<>(binds);
            all.addAll(List.of(Objects.requireNonNull(trailing)));
            return all.toArray();
        }
    }
}
