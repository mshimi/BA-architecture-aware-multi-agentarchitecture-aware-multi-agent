package com.example.demo.customer.internal.queries;

import com.example.demo.customer.ContactChannel;
import com.example.demo.customer.MessageCategory;
import com.example.demo.customer.internal.domain.profile.ConsentSource;
import com.example.demo.customer.internal.domain.profile.MarketingState;
import com.example.demo.customer.internal.domain.profile.SkillLevel;
import com.example.demo.customer.internal.domain.profile.TravelActivity;
import com.example.demo.iam.SignupSource;
import com.example.demo.language.Language;
import com.example.demo.shared.domain.money.Currency;
import java.time.LocalDate;
import java.util.Locale;

/**
 * The criteria of an admin customer search — every filter the back office works by, plus sorting and paging.
 * Every criterion is optional (null = "any") and they are AND-combined, the same contract as
 * {@code AdminBookingSearch}.
 *
 * <p><strong>The filters are the questions, not the columns.</strong> {@link #marketing} is a three-valued state
 * rather than the pair of consent timestamps it is derived from, {@link #hasWhatsapp} is "can we message them
 * there" rather than the same-as-phone flag, {@link #activity} + {@link #minSkillLevel} pick one of the four
 * skill columns by name, and {@link #ageFrom}/{@link #ageTo} filter a birthdate the way a person says it. Each is
 * a filter somebody actually asks for — "advanced divers who still let us email them", "customers with a phone
 * number who have gone quiet for six months", "standing consents we cannot prove" — expressed once here instead
 * of assembled differently by each caller.
 *
 * <p>Four independent windows, all inclusive:
 * <ul>
 *   <li>{@link #registeredFrom}/{@link #registeredTo} — the day the profile was created (UTC).</li>
 *   <li>{@link #lastActiveFrom}/{@link #lastActiveTo} — the day they were last seen (UTC).</li>
 *   <li>{@link #ageFrom}/{@link #ageTo} — whole years as of today. Customers with no birthdate never match a
 *       bounded age filter: an unknown age is not a young one.</li>
 *   <li>{@link #inactiveForDays} — the open-ended half of the activity window, stated the way the back office
 *       states it ("quiet for 180 days"). Combines with the others by AND like everything else.</li>
 * </ul>
 *
 * <p>A range whose bounds are the wrong way round is left exactly as given rather than silently swapped: it
 * matches nothing, which is a visibly empty table the user can correct, whereas a swap answers a question nobody
 * asked and looks like it worked.
 *
 * @param query               free text matched across name, email, phone and the separate WhatsApp number — the
 *                            single search box. The WhatsApp number is included because support pastes whichever
 *                            number the customer wrote from. Trimmed; blank is treated as absent so an empty box
 *                            does not filter everything out.
 * @param email               a specific address. Separate from {@link #query} because support pastes a whole
 *                            address and wants that customer, not everyone whose name contains it.
 * @param phone               a specific number, same reasoning.
 * @param nationality         ISO 3166-1 alpha-2, upper-cased here so a lower-case query string still matches.
 * @param signupSource        how the account was created. Null matches every source <em>including</em> the
 *                            legacy profiles that recorded none.
 * @param language            their saved language choice. Only matches an explicit choice — a customer following
 *                            the browser has no saved language and is not secretly English.
 * @param currency            their saved display currency, same reasoning.
 * @param marketing           where their consent stands: subscribed, unsubscribed, or never asked.
 * @param consentSource       the action that captured the consent — {@code LEGACY_IMPORT} finds the imported rows.
 * @param consentVerified     whether the consent rests on evidence. {@code false} with {@link #marketing} =
 *                            {@code GRANTED} is the re-confirmation worklist.
 * @param allowsCategory      customers who currently allow this kind of message — the audience check a campaign
 *                            runs before it sends. Already accounts for the consent gate.
 * @param allowsChannel       customers who permit this channel, wherever they ranked it.
 * @param preferredChannel    customers who ranked this channel <em>first</em>. Distinct from
 *                            {@link #allowsChannel}: "would rather be called" is not "may be called".
 * @param hasPhone            whether a number is on file.
 * @param hasWhatsapp         whether there is a number to message on WhatsApp, resolved through the
 *                            same-as-phone rule — the question, not the flag.
 * @param activity            which activity {@link #minSkillLevel} applies to. Ignored without a level, and vice
 *                            versa: a level with no activity does not say which of the four columns to read.
 * @param minSkillLevel       the lowest declared level that matches, ordered as the enum is. {@code BEGINNER}
 *                            therefore means "declared anything at all".
 * @param hasDietaryNotes     whether dietary free text is present — the guests a supplier must be briefed about.
 * @param hasAccessibilityNotes whether accessibility free text is present, same reasoning.
 * @param sort                the order. Never null — see {@link Sort#LAST_ACTIVE_DESC}.
 * @param page                zero-based.
 * @param size                capped at {@link #MAX_SIZE}; a non-positive size falls back to the default.
 */
public record AdminCustomerSearch(
        String query,
        String email,
        String phone,
        String nationality,
        SignupSource signupSource,
        Language language,
        Currency currency,
        MarketingState marketing,
        ConsentSource consentSource,
        Boolean consentVerified,
        MessageCategory allowsCategory,
        ContactChannel allowsChannel,
        ContactChannel preferredChannel,
        Boolean hasPhone,
        Boolean hasWhatsapp,
        TravelActivity activity,
        SkillLevel minSkillLevel,
        Boolean hasDietaryNotes,
        Boolean hasAccessibilityNotes,
        LocalDate registeredFrom,
        LocalDate registeredTo,
        LocalDate lastActiveFrom,
        LocalDate lastActiveTo,
        Integer inactiveForDays,
        Integer ageFrom,
        Integer ageTo,
        Sort sort,
        int page,
        int size) {

    /** The largest page this surface will serve, however large a {@code size} is asked for. */
    public static final int MAX_SIZE = 200;
    private static final int DEFAULT_SIZE = 20;

    public AdminCustomerSearch {
        query = blankToNull(query);
        email = blankToNull(email);
        phone = blankToNull(phone);
        nationality = upperOrNull(nationality);
        // a level says nothing without the activity it belongs to, and an activity nothing without a level
        if (activity == null || minSkillLevel == null || minSkillLevel == SkillLevel.NONE) {
            activity = null;
            minSkillLevel = null;
        }
        sort = sort == null ? Sort.LAST_ACTIVE_DESC : sort;
        page = Math.max(page, 0);
        size = size <= 0 ? DEFAULT_SIZE : Math.min(size, MAX_SIZE);
    }

    public static Builder builder() {
        return new Builder();
    }

    /** Rows to skip for {@link #page()} at {@link #size()}. */
    public int offset() {
        return page * size;
    }

    /**
     * The order an admin list is served in.
     *
     * <p>Named for what the user picks rather than for a column, so the read side can change how a sort is
     * satisfied without the console's query strings meaning something different.
     */
    public enum Sort {

        /** Most recently seen first — the default, because a back-office list is about who is around now. */
        LAST_ACTIVE_DESC,

        /** Newest customers first. */
        REGISTERED_DESC,

        /** Oldest customers first — the loyalty end of the list. */
        REGISTERED_ASC,

        /** By display name. Customers with no recorded name sort last rather than leading with blanks. */
        NAME_ASC,

        /** By email address. */
        EMAIL_ASC,

        /** Least complete profile first — the "chase these people for a phone number" worklist. */
        COMPLETENESS_ASC
    }

    /** Fluent builder — set only the criteria you want to filter on. */
    public static final class Builder {
        private String query;
        private String email;
        private String phone;
        private String nationality;
        private SignupSource signupSource;
        private Language language;
        private Currency currency;
        private MarketingState marketing;
        private ConsentSource consentSource;
        private Boolean consentVerified;
        private MessageCategory allowsCategory;
        private ContactChannel allowsChannel;
        private ContactChannel preferredChannel;
        private Boolean hasPhone;
        private Boolean hasWhatsapp;
        private TravelActivity activity;
        private SkillLevel minSkillLevel;
        private Boolean hasDietaryNotes;
        private Boolean hasAccessibilityNotes;
        private LocalDate registeredFrom;
        private LocalDate registeredTo;
        private LocalDate lastActiveFrom;
        private LocalDate lastActiveTo;
        private Integer inactiveForDays;
        private Integer ageFrom;
        private Integer ageTo;
        private Sort sort;
        private int page;
        private int size;

        public Builder query(String query) {
            this.query = query;
            return this;
        }

        public Builder email(String email) {
            this.email = email;
            return this;
        }

        public Builder phone(String phone) {
            this.phone = phone;
            return this;
        }

        public Builder nationality(String nationality) {
            this.nationality = nationality;
            return this;
        }

        public Builder signupSource(SignupSource signupSource) {
            this.signupSource = signupSource;
            return this;
        }

        public Builder language(Language language) {
            this.language = language;
            return this;
        }

        public Builder currency(Currency currency) {
            this.currency = currency;
            return this;
        }

        public Builder marketing(MarketingState marketing) {
            this.marketing = marketing;
            return this;
        }

        public Builder consentSource(ConsentSource consentSource) {
            this.consentSource = consentSource;
            return this;
        }

        public Builder consentVerified(Boolean consentVerified) {
            this.consentVerified = consentVerified;
            return this;
        }

        public Builder allowsCategory(MessageCategory allowsCategory) {
            this.allowsCategory = allowsCategory;
            return this;
        }

        public Builder allowsChannel(ContactChannel allowsChannel) {
            this.allowsChannel = allowsChannel;
            return this;
        }

        public Builder preferredChannel(ContactChannel preferredChannel) {
            this.preferredChannel = preferredChannel;
            return this;
        }

        public Builder hasPhone(Boolean hasPhone) {
            this.hasPhone = hasPhone;
            return this;
        }

        public Builder hasWhatsapp(Boolean hasWhatsapp) {
            this.hasWhatsapp = hasWhatsapp;
            return this;
        }

        /** Both or neither — a level with no activity does not say which column to read. */
        public Builder skill(TravelActivity activity, SkillLevel minLevel) {
            this.activity = activity;
            this.minSkillLevel = minLevel;
            return this;
        }

        public Builder hasDietaryNotes(Boolean hasDietaryNotes) {
            this.hasDietaryNotes = hasDietaryNotes;
            return this;
        }

        public Builder hasAccessibilityNotes(Boolean hasAccessibilityNotes) {
            this.hasAccessibilityNotes = hasAccessibilityNotes;
            return this;
        }

        /** The day the profile was created, inclusive on both ends. */
        public Builder registered(LocalDate from, LocalDate to) {
            this.registeredFrom = from;
            this.registeredTo = to;
            return this;
        }

        /** The day they were last seen, inclusive on both ends. */
        public Builder lastActive(LocalDate from, LocalDate to) {
            this.lastActiveFrom = from;
            this.lastActiveTo = to;
            return this;
        }

        /** Quiet for at least this many days — the open-ended form of {@link #lastActive}. */
        public Builder inactiveForDays(Integer days) {
            this.inactiveForDays = days;
            return this;
        }

        /** Whole years as of today, inclusive. Customers with no birthdate match neither bound. */
        public Builder age(Integer from, Integer to) {
            this.ageFrom = from;
            this.ageTo = to;
            return this;
        }

        public Builder sort(Sort sort) {
            this.sort = sort;
            return this;
        }

        public Builder page(int page, int size) {
            this.page = page;
            this.size = size;
            return this;
        }

        public AdminCustomerSearch build() {
            return new AdminCustomerSearch(query, email, phone, nationality, signupSource, language, currency,
                    marketing, consentSource, consentVerified, allowsCategory, allowsChannel, preferredChannel,
                    hasPhone, hasWhatsapp, activity, minSkillLevel, hasDietaryNotes, hasAccessibilityNotes,
                    registeredFrom, registeredTo, lastActiveFrom, lastActiveTo, inactiveForDays, ageFrom, ageTo,
                    sort, page, size);
        }
    }

    private static String blankToNull(String value) {
        return (value == null || value.isBlank()) ? null : value.trim();
    }

    private static String upperOrNull(String value) {
        String trimmed = blankToNull(value);
        return trimmed == null ? null : trimmed.toUpperCase(Locale.ROOT);
    }
}
