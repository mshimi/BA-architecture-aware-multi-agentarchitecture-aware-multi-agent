package com.example.demo.customer.internal.domain.profile;

import com.example.demo.shared.domain.money.Currency;
import com.example.demo.customer.CustomerEvent;
import com.example.demo.iam.SignupSource;
import com.example.demo.language.Language;
import jakarta.persistence.Column;
import jakarta.persistence.Embedded;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.Version;
import java.time.Instant;
import java.time.LocalDate;
import java.util.Locale;
import java.util.Objects;
import java.util.UUID;
import lombok.AccessLevel;
import lombok.NoArgsConstructor;
import org.springframework.data.domain.AbstractAggregateRoot;

/**
 * Aggregate root for a customer's profile — the full self-service profile that hangs off an {@code iam}
 * account (1:1; the {@code iam} {@code User} id <em>is</em> this aggregate's id).
 *
 * <p>Holds everything that is not <em>authentication</em>: the account's email and name copied from
 * registration, how to reach them ({@link ContactDetails}), what they opt into
 * ({@link CommunicationPreferences}), their activity proficiencies ({@link TravelPreferences}), optional
 * personal details (nationality, birthdate), locale defaults (preferred {@link Language} / {@link Currency}),
 * and a last-active timestamp. Liked excursions live in the separate {@code favorites} module.
 *
 * <p>The email and name are a <strong>denormalized copy</strong>, not a second source of truth — see the
 * fields. Credentials, verification and account state stay entirely in {@code iam}.
 *
 * <p>Every mutation registers a single {@link CustomerEvent.ProfileStateChanged}. The profile is created
 * lazily (the first time the customer touches any of it / first authenticated activity), so existing
 * accounts need no backfill.
 */
@Entity
@Table(name = "customer_profiles")
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class CustomerProfile extends AbstractAggregateRoot<CustomerProfile> {

    /** The {@code iam} {@code User} id — a profile is 1:1 with an account. */
    @Id
    @Column(name = "user_id")
    private UUID userId;

    /**
     * Optimistic lock. A profile looks like a single-writer aggregate — one account, one owner — but it is not:
     * {@code CustomerPreferenceListener} writes it asynchronously when the storefront reports a locale change,
     * an unsubscribe link writes it from outside any session, and the owner may be on their settings page at the
     * same moment. Two of those reads can overlap, and JPA writes the whole row back.
     *
     * <p>What makes that worth guarding is the consent record, not the preferences: a lost language choice is
     * nothing, whereas a stale write that resurrects a withdrawn {@link MarketingConsent} silently puts the
     * agency back to marketing at someone who unsubscribed. This turns that into a failed transaction the caller
     * can retry, instead of a compliance problem nobody observes.
     */
    @Version
    @Column(name = "version", nullable = false)
    private long version;

    /**
     * The account's email, seeded from {@code IamEvent.UserRegistered} so this module can identify a customer
     * in its own reads without calling {@code iam} per row.
     *
     * <p><strong>A copy, and read-only here.</strong> {@code iam} owns the address — it is the sign-in
     * identifier — so nothing in this module writes it. Nothing can change an email in {@code iam} today
     * either; the moment that is added, it must publish an event this module listens to or this column
     * quietly starts lying.
     */
    @Column(name = "email")
    private String email;

    /**
     * The name the customer goes by — seeded from registration and <strong>editable here</strong>.
     *
     * <p>This is the travel name: what appears on vouchers and on the manifest a supplier reads, so a customer
     * correcting their passport spelling must be able to change it without touching their account. It is
     * therefore allowed to diverge from {@code users.first_name}, which stays the registration record. Two
     * different questions — "who is this account" and "what name is this traveller booked under" — and this
     * one answers the second.
     */
    @Column(name = "first_name")
    private String firstName;

    /** Null is legitimate: a single-name account, or an OAuth provider that never split the name it gave us. */
    @Column(name = "last_name")
    private String lastName;

    /**
     * How this account was created — email + password, or which social provider. Answers the question support
     * asks first about any sign-in problem, and tells a read surface whether "reset your password" is even
     * meaningful for this customer. Null on profiles created before it was carried.
     */
    @Enumerated(EnumType.STRING)
    @Column(name = "signup_source")
    private SignupSource signupSource;

    @Embedded
    private ContactDetails contact;

    @Embedded
    private CommunicationPreferences communications;

    @Embedded
    private TravelPreferences travel;

    /** ISO 3166-1 alpha-2 country code of nationality; null = not provided. */
    @Column(name = "nationality", length = 2)
    private String nationality;

    @Column(name = "birthdate")
    private LocalDate birthdate;

    /** The customer's chosen UI/comms language; updated as they switch. Null = no explicit preference. */
    @Enumerated(EnumType.STRING)
    @Column(name = "preferred_language")
    private Language preferredLanguage;

    /** The customer's preferred display currency. Null = no explicit preference. */
    @Enumerated(EnumType.STRING)
    @Column(name = "preferred_currency")
    private Currency preferredCurrency;

    /** When the customer was last seen active (drives "last used language" + re-engagement). */
    @Column(name = "last_active_at")
    private Instant lastActiveAt;

    private Instant createdAt;
    private Instant updatedAt;

    /** Create an empty profile for an account, with the default opt-in posture. */
    public static CustomerProfile createFor(UUID userId) {
        CustomerProfile profile = new CustomerProfile();
        profile.userId = Objects.requireNonNull(userId, "userId");
        profile.contact = ContactDetails.empty();
        profile.communications = CommunicationPreferences.defaults();
        profile.travel = TravelPreferences.empty();
        Instant now = Instant.now();
        profile.createdAt = now;
        profile.updatedAt = now;
        profile.lastActiveAt = now;
        profile.registerEvent(new CustomerEvent.ProfileStateChanged(userId));
        return profile;
    }

    /**
     * Copy the account details from registration onto the profile. Called once, by the registration listener,
     * from what {@code IamEvent.UserRegistered} carried.
     *
     * <p>Deliberately a copy and not a lookup: naming a customer in this module's own reads should not mean a
     * call into {@code iam} per row. {@code iam} stays the source of truth — if it ever gains a rename or an
     * email change, it must publish an event that lands back here, or these fields start lying.
     */
    public void recordAccountDetails(String email, String firstName, String lastName, SignupSource signupSource) {
        this.email = blankToNull(email);
        this.firstName = blankToNull(firstName);
        this.lastName = blankToNull(lastName);
        this.signupSource = signupSource;
        touch();
    }

    /** The account's email as of registration, or {@code null} on a profile created before it was carried. */
    public String email() {
        return email;
    }

    public String firstName() {
        return firstName;
    }

    /** The surname, or {@code null} — a single-name account is legitimate. */
    public String lastName() {
        return lastName;
    }

    /** "Ada Lovelace", or just "Ada" when there is no surname. Null when no name was ever recorded. */
    public String displayName() {
        if (firstName == null) {
            return null;
        }
        return lastName == null ? firstName : firstName + " " + lastName;
    }

    /** How the account was created, or {@code null} on a profile created before it was carried. */
    public SignupSource signupSource() {
        return signupSource;
    }

    public void updateContact(ContactDetails contact) {
        this.contact = Objects.requireNonNull(contact, "contact");
        touch();
    }

    public void updateCommunications(CommunicationPreferences communications) {
        this.communications = Objects.requireNonNull(communications, "communications");
        touch();
    }

    /**
     * Record that the customer agreed to be marketed to, and through which action. Permission only — it opts
     * them into nothing by itself; they still pick the categories.
     */
    public void consentToMarketing(ConsentSource source) {
        this.communications = communications.withMarketingConsent(source);
        touch();
    }

    /**
     * The customer took their marketing permission back. Every marketing category falls silent with it, so an
     * unsubscribe link needs this one call and cannot leave a category running.
     */
    public void withdrawMarketingConsent() {
        this.communications = communications.withMarketingConsentWithdrawn();
        touch();
    }

    /** What the customer agreed to receive and how. */
    public CommunicationPreferences communications() {
        return communications;
    }

    /** How to reach them — the phone and WhatsApp numbers. Which channels they allow is on {@link #communications()}. */
    public ContactDetails contact() {
        return contact;
    }

    /** Their self-declared activity levels and the dietary / accessibility notes a supplier needs. */
    public TravelPreferences travel() {
        return travel;
    }

    /** When the profile was created — "customer since". */
    public Instant createdAt() {
        return createdAt;
    }

    /** When they were last seen active. */
    public Instant lastActiveAt() {
        return lastActiveAt;
    }

    public void updateTravelPreferences(TravelPreferences travel) {
        this.travel = Objects.requireNonNull(travel, "travel");
        touch();
    }

    /** Set optional personal details; pass {@code null} to clear either. */
    public void updatePersonalDetails(String nationality, LocalDate birthdate) {
        this.nationality = normalizeNationality(nationality);
        this.birthdate = birthdate;
        touch();
    }

    /**
     * The customer's own edit of who they travel as: name plus personal details, replacing the block.
     *
     * <p>Does not touch {@link #email} or {@link #signupSource} — those describe the account. Both names are
     * required on this path: a traveller editing their own record must state it in full, because this is the
     * name that goes on a voucher and onto a supplier's manifest, where half a name is a problem at the pier.
     * (Registration may still seed a null surname — a provider that hands back one name is not the customer
     * making a claim.)
     *
     * <p>Raises {@link CustomerEvent.NameChanged} only when a name genuinely differs, so resubmitting an
     * unchanged form wakes nobody.
     */
    public void updateIdentity(String firstName, String lastName, String nationality, LocalDate birthdate) {
        String given = require(firstName, "firstName");
        String family = require(lastName, "lastName");
        String previousFirst = this.firstName;
        String previousLast = this.lastName;

        this.firstName = given;
        this.lastName = family;
        this.nationality = normalizeNationality(nationality);
        this.birthdate = birthdate;
        touch();

        if (!Objects.equals(previousFirst, given) || !Objects.equals(previousLast, family)) {
            registerEvent(new CustomerEvent.NameChanged(userId, previousFirst, previousLast, given, family));
        }
    }

    /**
     * Change the address the customer is written to.
     *
     * <p><strong>Refused for an email + password account.</strong> That address is the account's sign-in
     * identifier, owned by {@code iam}; changing the copy here would leave the customer signing in with one
     * address and being written to at another, and nothing would report the split. Only a social account —
     * whose address arrived from the provider and is a contact detail, not a credential — may change it here.
     * The rule lives in the aggregate rather than the controller so no future caller can route around it.
     *
     * <p>An account whose signup method was never recorded is refused too. We cannot prove it is not a
     * password account, and the capability the profile page reads says the same — the two must not disagree,
     * or a client ignoring the flag would get further than one obeying it.
     *
     * <p>Raises {@link CustomerEvent.EmailChanged} only when the address genuinely differs.
     *
     * @throws IllegalStateException    if this account signs in with email + password, or its signup method
     *                                  is unknown.
     * @throws IllegalArgumentException if the address is blank.
     */
    public void changeEmail(String newEmail) {
        if (!canChangeEmail()) {
            throw new IllegalStateException(signupSource == SignupSource.EMAIL
                    ? "this account signs in with its email address; it cannot be changed here"
                    : "this account's signup method is unknown, so its address cannot be changed here");
        }
        String address = require(newEmail, "email");
        String previous = this.email;
        if (Objects.equals(previous, address)) {
            return; // not a change; no event, no version bump
        }
        this.email = address;
        touch();
        registerEvent(new CustomerEvent.EmailChanged(userId, previous, address));
    }

    /** Whether this customer may change the address they are contacted on — see {@link #changeEmail}. */
    public boolean canChangeEmail() {
        return signupSource != null && signupSource != SignupSource.EMAIL;
    }

    /**
     * The account's sign-in address moved in {@code iam} (the verified email-change flow) and this copy
     * follows. Deliberately NOT {@link #changeEmail}: that method's social-only guard protects the sign-in
     * identifier from being changed <em>here</em>, which is exactly what did NOT happen — iam changed it,
     * and this module only keeps up. Raises the same {@link CustomerEvent.EmailChanged}, so downstream
     * consumers see one kind of fact whichever door the change came through.
     *
     * @return whether anything moved (false = the copy already matched, an event redelivery)
     */
    public boolean followAccountEmail(String accountEmail) {
        String address = require(accountEmail, "email");
        String previous = this.email;
        if (Objects.equals(previous, address)) {
            return false;
        }
        this.email = address;
        touch();
        registerEvent(new CustomerEvent.EmailChanged(userId, previous, address));
        return true;
    }

    private static String require(String value, String field) {
        String trimmed = blankToNull(value);
        if (trimmed == null) {
            throw new IllegalArgumentException(field + " is required");
        }
        return trimmed;
    }

    public void preferLanguage(Language language) {
        this.preferredLanguage = language;
        touch();
    }

    public void preferCurrency(Currency currency) {
        this.preferredCurrency = currency;
        touch();
    }

    /**
     * Record that the customer was just active, optionally capturing the language they used (the "last used
     * language" becomes the preferred one). Pass {@code null} to only stamp the activity time.
     */
    public void recordActivity(Language usedLanguage) {
        this.lastActiveAt = Instant.now();
        if (usedLanguage != null) {
            this.preferredLanguage = usedLanguage;
        }
        touch();
    }

    public UUID userId() {
        return userId;
    }

    /** The saved phone number, or {@code null} when none is on file. */
    public String phone() {
        return contact == null ? null : contact.phone();
    }

    /** ISO 3166-1 alpha-2 nationality code, or {@code null} when not provided. */
    public String nationality() {
        return nationality;
    }

    /** The customer's birthdate, or {@code null} when not provided. */
    public LocalDate birthdate() {
        return birthdate;
    }

    public Language preferredLanguage() {
        return preferredLanguage;
    }

    public Currency preferredCurrency() {
        return preferredCurrency;
    }

    /**
     * Erase every personal detail this profile holds — the customer module's answer to
     * {@code IamEvent.UserDeleted}. The row and its id stay (the account's history references it; an id
     * names nobody), but the person goes: email, names, phone numbers, nationality, birthdate, the travel
     * notes (dietary and accessibility details are the most sensitive fields in the module), and the
     * marketing consent is withdrawn so no send can ever target the erased record. Locale preferences
     * remain — a language code identifies no one.
     */
    public void erase() {
        this.email = null;
        this.firstName = null;
        this.lastName = null;
        this.contact = ContactDetails.empty();
        this.travel = TravelPreferences.empty();
        this.nationality = null;
        this.birthdate = null;
        this.communications = communications == null
                ? CommunicationPreferences.defaults()
                : communications.withMarketingConsentWithdrawn();
        touch();
    }

    private void touch() {
        this.updatedAt = Instant.now();
        registerEvent(new CustomerEvent.ProfileStateChanged(userId));
    }

    private static String blankToNull(String value) {
        return (value == null || value.isBlank()) ? null : value.trim();
    }

    private static String normalizeNationality(String code) {
        if (code == null || code.isBlank()) {
            return null;
        }
        String value = code.trim().toUpperCase(Locale.ROOT);
        if (!value.matches("[A-Z]{2}")) {
            throw new IllegalArgumentException("nationality must be a 2-letter ISO country code: " + code);
        }
        return value;
    }
}
