package com.example.demo.content.internal.domain.pages.companypage;

import com.example.demo.content.internal.domain.pages.Section;
import com.example.demo.content.internal.domain.pages.Translations;
import com.example.demo.shared.domain.i18n.Translated;

/**
 * The registered address — printed on the contact page, in the legal pages and (once it exists) in the imprint.
 *
 * <p>Every line except the {@code postalCode} is {@link Translated}. That is not over-engineering: the storefront
 * ships twelve languages including Russian and Ukrainian, and an address is routinely transliterated for them, while
 * region and country names differ outright ({@code North Rhine-Westphalia} / {@code Nordrhein-Westfalen}). Where a
 * value genuinely is identical everywhere — the street, the city of Herne — the default is filled with the same
 * value in all twelve via {@link Translations#same}, so an admin can still localise it later without a code change.
 *
 * <p>The {@code postalCode} is a routing code, not language, so it stays a plain {@link String}.
 */
public record CompanyAddress(String key, boolean visible, Translated<String> street, String postalCode,
        Translated<String> city, Translated<String> region, Translated<String> country) implements Section {

    /** The stable section key for the address block. */
    public static final String KEY = "address";

    /** The built-in default — the registered seat in Herne, North Rhine-Westphalia. */
    public static CompanyAddress defaults() {
        return new CompanyAddress(
                KEY,
                true,
                Translations.same("Bahnhofstraße 1"),
                "44623",
                Translations.same("Herne"),
                Translations.of("North Rhine-Westphalia",
                        "Nordrhein-Westfalen",
                        "Северный Рейн-Вестфалия",
                        "Renania Settentrionale-Vestfalia",
                        "Noordrijn-Westfalen",
                        "Nadrenia Północna-Westfalia",
                        "Північний Рейн-Вестфалія",
                        "Renania del Norte-Westfalia",
                        "Severní Porýní-Vestfálsko",
                        "Renania de Nord-Westfalia",
                        "Észak-Rajna-Vesztfália",
                        "Rhénanie-du-Nord-Westphalie"),
                Translations.of("Germany",
                        "Deutschland",
                        "Германия",
                        "Germania",
                        "Duitsland",
                        "Niemcy",
                        "Німеччина",
                        "Alemania",
                        "Německo",
                        "Germania",
                        "Németország",
                        "Allemagne"));
    }
}
