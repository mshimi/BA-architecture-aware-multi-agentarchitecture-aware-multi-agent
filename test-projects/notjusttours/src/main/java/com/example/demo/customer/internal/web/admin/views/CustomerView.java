package com.example.demo.customer.internal.web.admin.views;

import com.example.demo.customer.ContactChannel;
import com.example.demo.customer.internal.domain.profile.MarketingState;
import com.example.demo.customer.internal.web.admin.views.CustomerViewParts.AccountView;
import com.example.demo.customer.internal.web.admin.views.CustomerViewParts.CompletenessView;
import com.example.demo.customer.internal.web.admin.views.CustomerViewParts.ConsentView;
import com.example.demo.customer.internal.web.admin.views.CustomerViewParts.FlagView;
import com.example.demo.customer.internal.web.admin.views.CustomerViewParts.Labelled;
import com.example.demo.customer.internal.web.admin.views.CustomerViewParts.LifecycleView;
import com.example.demo.customer.internal.web.admin.views.CustomerViewParts.LocalePreferenceView;
import com.example.demo.customer.internal.web.admin.views.CustomerViewParts.MessagingView;
import com.example.demo.customer.internal.web.admin.views.CustomerViewParts.PersonView;
import com.example.demo.customer.internal.web.admin.views.CustomerViewParts.ReachabilityView;
import com.example.demo.customer.internal.web.admin.views.CustomerViewParts.TravelView;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

/**
 * The admin console's read models for a customer — the shapes behind {@code /api/admin/customers}.
 *
 * <p>Two of them, because the back office does two different things with a customer and they want opposite
 * shapes: {@link CustomerSummary} is a row in a table somebody scans a hundred of, and {@link CustomerDetailsView}
 * is the one person somebody is dealing with. Mixing them costs either the list (nested blocks a table cannot
 * render, fetched for rows nobody opens) or the detail screen (a flat row that answers none of the questions an
 * agent actually has). The list endpoint therefore pages summaries and never details.
 *
 * <p><strong>Neither is the entity.</strong> {@code CustomerProfile} is shaped for storage — a phone column, a
 * same-as-phone flag, a ranked channel list, six opt-in booleans, four skill columns, two consent timestamps. An
 * agent opening this screen is asking: <em>who is this, how do I reach them right now, what am I allowed to send
 * them, what must the supplier know, and is anything wrong.</em> Not one of those is a column, and every one of
 * them is a combination of several. The combination is done here, on the side that owns the rules, because a
 * console that recombined them would be reimplementing domain logic in TypeScript and would drift from it the
 * first time the logic moved — silently, and in the direction of telling a customer something untrue.
 *
 * <p>What that costs is worth naming: these views are <strong>wider than the row</strong> and cannot be served by
 * selecting columns. The list is a projection with the derivations applied per row; the detail screen loads the
 * aggregate. That is the deliberate trade — a table that is cheap to render for a read that is slightly more
 * expensive to assemble.
 *
 * <p><strong>Admin is the full-information audience.</strong> Everything the profile holds is here, including the
 * consent provenance and the free-text notes, the same way the admin booking views carry supplier cost. What is
 * <em>not</em> here is anything this module does not own: no credentials, no verification state, no account
 * lifecycle. Those live in {@code iam} and are that module's to expose.
 *
 * <p><strong>Nulls are meaningful and are not stripped.</strong> A null {@code phone} means "never given", which
 * a screen renders as an empty field to chase — an absent key would be indistinguishable from a field the backend
 * forgot to send. Empty <em>collections</em> ship as {@code []}, and a block that could not be built at all (a
 * profile mid-migration with no contact details) degrades to a null block rather than failing the read.
 */
public interface CustomerView {

    /**
     * One customer in full — the single-customer screen.
     *
     * <p>Grouped the way the screen is, one block per question an agent has. The blocks are independent: a
     * console can render the header before the messaging matrix means anything to it, and a block that could not
     * be assembled arrives null rather than taking the page down with it.
     *
     * @param account      the account behind the profile, framed as what support can do for this person rather
     *                     than as the provider name it is derived from.
     * @param person       who they are — the name, the address, the personal details.
     * @param reachability every way to contact them, each with a verdict and, when it is no, the reason.
     * @param messaging    what may be sent to them and on what, with the consent gate already applied.
     * @param consent      the marketing permission with its proof — the compliance answer, not the flag.
     * @param locale       what they chose to be dealt with in.
     * @param travel       what they do, and the notes a supplier has to be told.
     * @param lifecycle    how long they have been a customer and when they were last seen.
     * @param completeness how much of the profile is filled in, and what to chase.
     * @param flags        what is worth noticing about this customer, most severe first. Empty when nothing is.
     *                     The same list the summary row badges, so a row and the screen it opens never disagree.
     */
    record CustomerDetailsView(
            AccountView account,
            PersonView person,
            ReachabilityView reachability,
            MessagingView messaging,
            ConsentView consent,
            LocalePreferenceView locale,
            TravelView travel,
            LifecycleView lifecycle,
            CompletenessView completeness,
            List<FlagView> flags) {
    }

    /**
     * One customer as a row in the admin list — the shape behind the paged search.
     *
     * <p><strong>Flat on purpose.</strong> A table renders cells, sorts on them and puts them in a CSV; nested
     * blocks make all three awkward, so everything here is a scalar or a short list. Where the detail screen
     * carries a block, this carries the one value a column shows: {@code preferredChannel} instead of every
     * route, {@code subscriptions} instead of the permission matrix, {@code marketing} instead of the consent
     * record with its provenance.
     *
     * <p>It is still not the row. {@code displayName}, {@code initials}, {@code age}, {@code daysSinceLastActive},
     * {@code dormant}, {@code subscriptions}, {@code profileCompletion} and {@code flags} are all derived — which
     * is the point: a table that sorts by "least complete profile" or filters to "dormant, still subscribed" is
     * doing back-office work, and it can only do it if the backend hands it those values rather than the columns
     * they come from.
     *
     * @param id                  the account id. What a row links to.
     * @param displayName         the name to print, already joined. Null when none was ever recorded.
     * @param initials            one or two letters for the avatar cell.
     * @param email               the address on file.
     * @param phone               the number on file, or null. The column an agent scans before calling.
     * @param nationality         ISO 3166-1 alpha-2, or null — the console renders the flag from the code.
     * @param age                 years as of today, or null when no birthdate. Sortable; the birthdate itself is
     *                            on the detail screen, since a table wants the number, not the date.
     * @param signIn              how the account was created, or null on a legacy profile.
     * @param languageCode        their saved language tag, or null when they never chose one.
     * @param currencyCode        their saved currency, or null.
     * @param preferredChannel    the channel they asked to be tried first. Never null — email is always ranked.
     * @param reachableBeyondEmail whether anything other than email both is permitted and has an address. The
     *                            column that answers "can I actually message this person" without opening them.
     * @param marketing           where their marketing consent stands. Three values, not a boolean: a
     *                            re-engagement list wants the unsubscribed and must not touch the never-asked.
     * @param marketingVerified   whether that consent rests on evidence. False on a standing legacy-import
     *                            consent — honoured, but the row to re-confirm rather than trust.
     * @param subscriptions       how many message categories are currently allowed.
     * @param memberSince         when the profile was created.
     * @param lastActiveAt        when they were last seen, or null if never.
     * @param daysSinceLastActive whole days since, or null. The default sort of a back-office list.
     * @param dormant             whether they are past the inactivity threshold — precomputed so every screen
     *                            greys the same rows.
     * @param profileCompletion   0–100. What the "chase these customers" list sorts ascending by.
     * @param flags               the badges for this row, most severe first. Empty when there is nothing to say.
     */
    record CustomerSummary(
            UUID id,
            String displayName,
            String initials,
            String email,
            String phone,
            String nationality,
            Integer age,
            Labelled signIn,
            String languageCode,
            String currencyCode,
            ContactChannel preferredChannel,
            boolean reachableBeyondEmail,
            MarketingState marketing,
            boolean marketingVerified,
            int subscriptions,
            Instant memberSince,
            Instant lastActiveAt,
            Integer daysSinceLastActive,
            boolean dormant,
            int profileCompletion,
            List<FlagView> flags) {
    }
}
