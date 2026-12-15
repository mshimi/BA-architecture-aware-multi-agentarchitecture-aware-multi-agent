package com.example.demo.content.internal.domain.pages;

import com.example.demo.content.internal.domain.pages.aboutpage.AboutPage;
import com.example.demo.content.internal.domain.pages.auth.ForgotPasswordPage;
import com.example.demo.content.internal.domain.pages.auth.LoginPage;
import com.example.demo.content.internal.domain.pages.auth.RegisterPage;
import com.example.demo.content.internal.domain.pages.auth.RegisterSuccessPage;
import com.example.demo.content.internal.domain.pages.auth.ResetPasswordPage;
import com.example.demo.content.internal.domain.pages.auth.TotpPage;
import com.example.demo.content.internal.domain.pages.auth.VerifyEmailPage;
import com.example.demo.content.internal.domain.pages.careerspage.CareersPage;
import com.example.demo.content.internal.domain.pages.companypage.CompanyPage;
import com.example.demo.content.internal.domain.pages.contactpage.ContactPage;
import com.example.demo.content.internal.domain.pages.partnerspage.PartnersPage;
import com.example.demo.content.internal.domain.pages.cookiespage.CookiesPage;
import com.example.demo.content.internal.domain.pages.excursionspage.ExcursionsPage;
import com.example.demo.content.internal.domain.pages.faqpage.FaqPage;
import com.example.demo.content.internal.domain.pages.imprintpage.ImprintPage;
import com.example.demo.content.internal.domain.pages.layoutpage.LayoutPage;
import com.example.demo.content.internal.domain.pages.privacypage.PrivacyPage;
import com.example.demo.content.internal.domain.pages.termspage.TermsPage;
import com.example.demo.content.internal.domain.pages.transferspage.TransfersPage;
import com.example.demo.content.internal.domain.pages.homepage.Homepage;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * The registry of pages that ship a built-in default. A page's {@link Page#sections() default sections} are served
 * until an admin saves an override; a key with no default here simply has none. Register each new {@link Page} once.
 */
public final class PageDefaults {

    private static final List<Page> PAGES = List.of(
            new Homepage(), new AboutPage(), new ExcursionsPage(), new TransfersPage(), new FaqPage(), new LoginPage(),
            new RegisterPage(), new ForgotPasswordPage(), new ResetPasswordPage(), new TotpPage(),
            new RegisterSuccessPage(), new VerifyEmailPage(), new CompanyPage(), new TermsPage(), new PrivacyPage(),
            new CookiesPage(), new ImprintPage(), new ContactPage(), new LayoutPage(), new CareersPage(),
            new PartnersPage());

    private PageDefaults() {
    }

    /** The default sections for {@code pageKey}, or empty if that page ships no default. */
    public static Optional<List<Section>> forKey(String pageKey) {
        return find(pageKey).map(Page::sections);
    }

    /** Whether {@code pageKey} names a registered {@link Page} — the allowlist for what may be saved. */
    public static boolean isRegistered(String pageKey) {
        return find(pageKey).isPresent();
    }

    /** Every registered page key, in registration order — the universe of pages the frontend can fetch. */
    public static List<String> registeredKeys() {
        return PAGES.stream().map(Page::key).toList();
    }

    /**
     * The section types {@code pageKey} is composed of — the allowlist for what may be saved onto it. Derived from the
     * page's own defaults, so a page's composition is declared once (in its {@link Page} class) rather than twice.
     * {@link Section} is a single global {@link com.fasterxml.jackson.annotation.JsonSubTypes} registry, so without
     * this any section type deserializes onto any page (an {@code authAside} could be saved onto {@code home}).
     *
     * <p>Types, not instances: a page may carry two sections of the same type under different
     * {@link Section#key() keys} — that is the documented way to have, say, two hero banners.
     */
    public static Set<Class<?>> allowedSectionTypes(String pageKey) {
        return forKey(pageKey).orElseGet(List::of).stream()
                .map(Object::getClass)
                .collect(Collectors.toUnmodifiableSet());
    }

    private static Optional<Page> find(String pageKey) {
        return PAGES.stream().filter(page -> page.key().equals(pageKey)).findFirst();
    }
}
