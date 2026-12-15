package com.example.demo.content.internal.domain.pages.companypage;

import com.example.demo.content.internal.domain.pages.Section;
import com.example.demo.content.internal.domain.pages.Translations;
import com.example.demo.shared.domain.i18n.Translated;

/**
 * The trust numbers — how many travellers, how many reviews, the average rating, how many experiences, how long
 * we have been running, and the support window. One canonical set, because these same figures are quoted on the
 * homepage (twice: the why-choose-us band and the testimonials badge), on the About page, and on every auth poster.
 * Stating them in four places is how they drift apart, which they already had: the homepage said {@code 300+}
 * experiences while About said {@code 250+}.
 *
 * <p>Every figure is {@link Translated}, and that is not box-ticking. Number <em>formatting</em> is genuinely
 * language-dependent: German writes the average rating {@code 4,9} and fifty thousand as {@code 50.000+}, Polish
 * abbreviates thousands as {@code tys.}, Russian as {@code тыс.} Storing these as plain strings — which the existing
 * per-page stats do — shows a German visitor {@code 4.9} and {@code 50k+}, which reads as broken to them.
 *
 * <p>They are display strings rather than numbers on purpose: {@code 50k+} is a marketing rounding, not a count, and
 * nothing computes with them. A live count would come from the booking and review modules, not from content.
 */
public record CompanyStats(String key, boolean visible, Translated<String> travellers, Translated<String> reviews,
        Translated<String> averageRating, Translated<String> ratingScale, Translated<String> experiences,
        Translated<String> yearsActive, Translated<String> supportHours) implements Section {

    /** The stable section key for the trust numbers. */
    public static final String KEY = "stats";

    /**
     * The built-in defaults, reconciled from the values that were scattered across the pages. Where two pages
     * disagreed the higher, more recent homepage figure wins ({@code 300+} experiences, not About's {@code 250+}).
     */
    /**
     * Ships <strong>hidden</strong>. Every figure below is invented: 50k travellers and 12k reviews for a company
     * that began trading in 2026, a 4.9 average no query produced, and "24/7" support from a one-person business.
     * A fabricated rating presented as a platform statistic is the kind of claim EU consumer rules treat as an
     * unfair practice rather than as optimism, so it is not shown at all until the numbers are real.
     *
     * <p>Kept rather than deleted so the layout survives, but when it returns the values must come from live data.
     * These are frozen strings — that is why "8" years never aged, and why this block disagreed with
     * {@code AboutStats} about how many experiences the catalogue holds.
     */
    public static CompanyStats defaults() {
        return new CompanyStats(
                KEY,
                false,
                Translations.of("50k+",
                        "50.000+",
                        "50 тыс.+",
                        "50k+",
                        "50k+",
                        "50 tys.+",
                        "50 тис.+",
                        "50k+",
                        "50 tis.+",
                        "50k+",
                        "50e+",
                        "50k+"),
                Translations.of("12k+",
                        "12.000+",
                        "12 тыс.+",
                        "12k+",
                        "12k+",
                        "12 tys.+",
                        "12 тис.+",
                        "12k+",
                        "12 tis.+",
                        "12k+",
                        "12e+",
                        "12k+"),
                // Decimal comma in every language here except English.
                Translations.of("4.9", "4,9", "4,9", "4,9", "4,9", "4,9", "4,9", "4,9", "4,9", "4,9", "4,9", "4,9"),
                Translations.of("5.0", "5,0", "5,0", "5,0", "5,0", "5,0", "5,0", "5,0", "5,0", "5,0", "5,0", "5,0"),
                Translations.same("300+"),
                Translations.same("8"),
                Translations.same("24/7"));
    }
}
