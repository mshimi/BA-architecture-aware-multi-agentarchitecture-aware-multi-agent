/**
 * The {@code customer} module: a customer's self-service profile — everything about a guest that is
 * <em>not</em> identity/authentication (which stays in {@code iam}). A profile hangs off an {@code iam}
 * account by id (1:1), referencing it loosely (no code coupling).
 *
 * <p><strong>Aggregates</strong> (domain design — write/read sides, events consumers and web come later):
 * <ul>
 *   <li>{@code CustomerProfile} — the full profile, 1:1 with the account (its id <em>is</em> the user id).
 *       Owns value objects:
 *       <ul>
 *         <li>{@code ContactDetails} — phone, the WhatsApp number (a flag says "same as the phone" so the two
 *             cannot drift; a separate number is stored only when it genuinely differs), and the preferred
 *             {@code ContactChannel}, which is forced back to email when nothing can be delivered on it;</li>
 *         <li>{@code CommunicationPreferences} — one switch per {@link com.example.demo.customer.MessageCategory}
 *             (booking updates, trip reminders, review requests, promotions, newsletter, abandoned cart) and one
 *             per channel beyond email (SMS, WhatsApp, push), plus the {@code MarketingConsent} record — when
 *             consent was given, through which {@code ConsentSource}, and when it was withdrawn. Booking updates
 *             cannot be switched off; marketing categories cannot be on without a standing consent;</li>
 *         <li>{@code TravelPreferences} — typed {@code SkillLevel}s (dive / kitesurf / surf / freediving) +
 *             dietary &amp; accessibility notes;</li>
 *       </ul>
 *       plus optional personal details (nationality ISO code, birthdate), locale defaults (preferred
 *       {@link com.example.demo.language.Language} / {@link com.example.demo.currency.Currency}), and a
 *       last-active timestamp (the "last used language").</li>
 * </ul>
 *
 * <p>Excursion "likes" used to live here as a {@code FavoriteExcursion} aggregate; they now have their own
 * {@code favorites} module (so liking never touches the profile and the module can react to the guest-merge event
 * without a cycle).
 *
 * <p>Public API so far: {@link com.example.demo.customer.CustomerEvent} (one {@code StateChanged} per
 * aggregate), {@link com.example.demo.customer.MessageCategory} (the unit of consent, so anything about to
 * message a customer can ask permission in their language) and {@link com.example.demo.customer.CustomerQueries}
 * — locale preferences, booking-field pre-fill, and {@code communicationConsent}, which a sender must read as
 * "nothing but booking updates" when it comes back empty. The aggregates, value objects, enums and repository
 * ports live under {@code internal}.
 *
 * <p><strong>Web surface</strong> ({@code internal/web/customer}): {@code POST /api/customer/preferences/language}
 * — the customer's own language choice. The profile changed is always the authenticated caller's; the id comes
 * from the principal and no endpoint accepts one.
 *
 * <p>Relationship to other modules: the shared reference enums {@code language} and {@code currency}; the
 * {@code iam} user and the (future) {@code catalog} excursion by id. Since the language endpoint landed there is
 * also a <strong>bean</strong> dependency on {@code language} — {@code internal/external/LanguageGateway} asks
 * {@code LanguageQueries} which languages the storefront currently offers, because a customer must not be parked
 * on one that is switched off (every email would silently fall back to English). That edge is why the module's
 * sliced test bootstraps with {@code ALL_DEPENDENCIES}.
 *
 * <p><strong>Do not swap the controller's {@code @CurrentCustomer} for {@code security}'s.</strong> It uses the
 * twin in {@code shared.web} on purpose: {@code security} reads this module for the session response's locale
 * block, so importing {@code security} back here is a module cycle and {@code ModularityTests} fails on it. The
 * {@code shared} twin reads the same token claims and returns the same 401/403.
 */
package com.example.demo.customer;
