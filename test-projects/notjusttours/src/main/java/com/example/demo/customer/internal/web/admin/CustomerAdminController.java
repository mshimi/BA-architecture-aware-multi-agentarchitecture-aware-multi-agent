package com.example.demo.customer.internal.web.admin;

import com.example.demo.customer.ContactChannel;
import com.example.demo.customer.MessageCategory;
import com.example.demo.customer.internal.domain.profile.ConsentSource;
import com.example.demo.customer.internal.domain.profile.MarketingState;
import com.example.demo.customer.internal.domain.profile.SkillLevel;
import com.example.demo.customer.internal.domain.profile.TravelActivity;
import com.example.demo.customer.internal.queries.AdminCustomerQueries;
import com.example.demo.customer.internal.queries.AdminCustomerSearch;
import com.example.demo.customer.internal.web.admin.views.CustomerView.CustomerDetailsView;
import com.example.demo.customer.internal.web.admin.views.CustomerView.CustomerSummary;
import com.example.demo.iam.SignupSource;
import com.example.demo.language.Language;
import com.example.demo.shared.Page;
import com.example.demo.shared.domain.money.Currency;
import java.time.LocalDate;
import java.util.Locale;
import java.util.UUID;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

/**
 * The admin customers surface ({@code /api/admin/customers}, ROLE_ADMIN via the global admin rule). Read-only
 * and <strong>full-information</strong>: the whole profile including the consent provenance and the free-text
 * notes a supplier has to be briefed on, the same way the admin booking surface carries supplier cost.
 *
 * <p>Two reads, shaped by what the back office does with a customer:
 * <ul>
 *   <li>{@link #customers} — the searchable, sortable list. Answers the {@code {items, page, size, total}}
 *       envelope over {@link CustomerSummary}, one flat row per customer.</li>
 *   <li>{@link #customer} — one customer in full, for the single-customer screen.</li>
 * </ul>
 *
 * <p>The list <strong>never returns details</strong>. A row is a table cell and a detail screen is a set of
 * nested blocks; serving the latter for a hundred rows would fetch the whole profile of ninety-nine customers
 * nobody opened. Both are assembled by one mapper from one row type, so a badge on a row and the badge on the
 * screen it opens are the same computation.
 *
 * <p><strong>Read-only on purpose.</strong> Everything a profile holds is the customer's own statement about
 * themselves — their name as they travel, their numbers, what they agreed to receive. An admin write endpoint
 * here would let the back office edit a consent record, which is precisely the thing whose value is that nobody
 * but the customer touched it. Support changes a customer's mind by asking them, not by editing the row.
 */
@RestController
@RequestMapping("/api/admin/customers")
class CustomerAdminController {

    private final AdminCustomerQueries queries;
    private final AdminCustomerMapper mapper;

    CustomerAdminController(AdminCustomerQueries queries, AdminCustomerMapper mapper) {
        this.queries = queries;
        this.mapper = mapper;
    }

    /**
     * Customers matching the filters — every one optional and AND-combined — sorted and paged.
     *
     * <p>{@code language} accepts a tag ({@code de}, {@code de-DE}) as well as the constant name, so the value a
     * row hands back in {@code languageCode} can be sent straight back as a filter. Every other enum parameter
     * takes its constant name. An unparseable value is a {@code 400} from the app-wide advice.
     *
     * @param query              free text over name, email, phone and the separate WhatsApp number — the single
     *                           search box.
     * @param inactiveForDays    quiet for at least this many days; the open-ended form of the last-active window.
     * @param minSkillLevel      applies to {@code activity}; either without the other is ignored, since a level
     *                           alone does not say which proficiency to read.
     */
    @GetMapping
    Page<CustomerSummary> customers(
            @RequestParam(required = false) String query,
            @RequestParam(required = false) String email,
            @RequestParam(required = false) String phone,
            @RequestParam(required = false) String nationality,
            @RequestParam(required = false) SignupSource signupSource,
            @RequestParam(required = false) String language,
            @RequestParam(required = false) Currency currency,
            @RequestParam(required = false) MarketingState marketing,
            @RequestParam(required = false) ConsentSource consentSource,
            @RequestParam(required = false) Boolean consentVerified,
            @RequestParam(required = false) MessageCategory allowsCategory,
            @RequestParam(required = false) ContactChannel allowsChannel,
            @RequestParam(required = false) ContactChannel preferredChannel,
            @RequestParam(required = false) Boolean hasPhone,
            @RequestParam(required = false) Boolean hasWhatsapp,
            @RequestParam(required = false) TravelActivity activity,
            @RequestParam(required = false) SkillLevel minSkillLevel,
            @RequestParam(required = false) Boolean hasDietaryNotes,
            @RequestParam(required = false) Boolean hasAccessibilityNotes,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate registeredFrom,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate registeredTo,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate lastActiveFrom,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate lastActiveTo,
            @RequestParam(required = false) Integer inactiveForDays,
            @RequestParam(required = false) Integer ageFrom,
            @RequestParam(required = false) Integer ageTo,
            @RequestParam(required = false) AdminCustomerSearch.Sort sort,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {

        AdminCustomerSearch search = AdminCustomerSearch.builder()
                .query(query).email(email).phone(phone).nationality(nationality)
                .signupSource(signupSource).language(language(language)).currency(currency)
                .marketing(marketing).consentSource(consentSource).consentVerified(consentVerified)
                .allowsCategory(allowsCategory).allowsChannel(allowsChannel).preferredChannel(preferredChannel)
                .hasPhone(hasPhone).hasWhatsapp(hasWhatsapp)
                .skill(activity, minSkillLevel)
                .hasDietaryNotes(hasDietaryNotes).hasAccessibilityNotes(hasAccessibilityNotes)
                .registered(registeredFrom, registeredTo)
                .lastActive(lastActiveFrom, lastActiveTo)
                .inactiveForDays(inactiveForDays)
                .age(ageFrom, ageTo)
                .sort(sort)
                .page(page, size)
                .build();
        return mapper.toPage(queries.search(search));
    }

    /**
     * One customer in full, by account id.
     *
     * <p>{@code 404} when there is no profile — which includes the real, if rare, case of an account that
     * registered moments ago: provisioning runs asynchronously off {@code IamEvent.UserRegistered}, so the row
     * genuinely is not there yet and the caller should retry rather than be shown a fabricated empty profile.
     */
    @GetMapping("/{id}")
    CustomerDetailsView customer(@PathVariable UUID id) {
        return queries.byId(id)
                .map(mapper::toDetails)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "No customer profile " + id));
    }

    /**
     * The {@code language} filter as a {@link Language}, accepting a tag ({@code de}, {@code de-DE}) or the
     * constant name ({@code GERMAN}) alike.
     *
     * <p>Both forms because the two ends of this API disagree otherwise: a summary row reports
     * {@code languageCode} as the tag, and a console that fed that value straight back as a filter would
     * otherwise get a {@code 400} for using the value we just handed it.
     */
    private static Language language(String value) {
        if (value == null || value.isBlank()) {
            return null;
        }
        String trimmed = value.trim();
        int separator = trimmed.indexOf('-');
        String primary = separator > 0 ? trimmed.substring(0, separator) : trimmed;
        try {
            return Language.fromCode(primary.toLowerCase(Locale.ROOT));
        } catch (IllegalArgumentException notATag) {
            return Language.valueOf(trimmed.toUpperCase(Locale.ROOT));
        }
    }
}
