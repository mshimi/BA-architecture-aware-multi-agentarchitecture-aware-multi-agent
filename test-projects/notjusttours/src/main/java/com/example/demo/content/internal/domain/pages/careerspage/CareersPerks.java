package com.example.demo.content.internal.domain.pages.careerspage;

import com.example.demo.content.internal.domain.pages.Section;
import com.example.demo.content.internal.domain.pages.Translations;
import com.example.demo.shared.domain.i18n.Translated;
import java.util.List;

/**
 * The "what you get" checklist. Stable {@link #key()} is {@code "careersPerks"}.
 *
 * <p>A plain list of lines rather than a list of records: a perk is one sentence with a tick beside it, and giving
 * each a title and a body would invent a structure the band does not have.
 */
public record CareersPerks(String key, boolean visible, Translated<String> eyebrow, Translated<String> heading,
        List<Translated<String>> perks) implements Section {

    /** The stable section key for the careers perks list. */
    public static final String KEY = "careersPerks";

    public CareersPerks {
        perks = perks == null ? List.of() : List.copyOf(perks);
    }

    /** The built-in default perks — shown, six lines, the copy the storefront shipped with. */
    /**
     * Ships <strong>hidden</strong>. These are employment terms, and the business has no employees to offer them
     * to: a learning budget, two trips a year, equipment of your choosing, and "a real office in Herne if you want
     * one" — there is no office. The contact page shipped the same invented address as a "Büro" row and it has been
     * removed; promising a desk in it on a careers page is the same fiction pointed at a candidate.
     *
     * <p>Worse than marketing puffery, because someone might make a decision about their livelihood on it. The
     * page itself stays: {@code CareersRoles} correctly ships no vacancies and renders "nothing open right now",
     * so a speculative application still reaches us. This block comes back when the terms behind it exist.
     */
    public static CareersPerks defaults() {
        return new CareersPerks(
                KEY,
                false,
                Translations.englishOnly("What you get"),
                Translations.englishOnly("The practical part"),
                List.of(
                        Translations.englishOnly("Remote-friendly, with a real office in Herne if you want one"),
                        Translations.englishOnly("Flexible hours — we care when you deliver, not when you log on"),
                        Translations.englishOnly("A learning budget you don't have to justify twice"),
                        Translations.englishOnly("Two trips a year on us, because you should know what we sell"),
                        Translations.englishOnly("Proper equipment, your choice of machine"),
                        Translations.englishOnly("30 days' holiday, and we notice if you don't take them")));
    }
}
