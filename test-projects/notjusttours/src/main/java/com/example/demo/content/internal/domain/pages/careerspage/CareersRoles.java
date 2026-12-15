package com.example.demo.content.internal.domain.pages.careerspage;

import com.example.demo.content.internal.domain.pages.Section;
import com.example.demo.content.internal.domain.pages.Translations;
import com.example.demo.shared.domain.i18n.Translated;
import java.util.List;

/**
 * The open-roles list. Stable {@link #key()} is {@code "careersRoles"}; each role hides independently.
 *
 * <p><strong>Ships with no roles at all</strong>, and that is the point. The four openings the storefront shipped
 * with were flagged as placeholder content in the component itself — invented job adverts on a live careers page
 * invite real applications for jobs that do not exist. The empty state is a first-class part of this band, not a
 * failure mode: it says "nothing open, tell us about yourself anyway" and keeps a working call to action, which is
 * why the section stays <em>visible</em> while its list is empty.
 *
 * <p>The heading changes with the list, so both wordings are stored. Applying is a {@code mailto:} the page builds
 * from the company address; no address is stored here.
 */
public record CareersRoles(String key, boolean visible, Translated<String> eyebrow, Translated<String> heading,
        Translated<String> emptyHeading, Translated<String> emptyBody, Translated<String> emptyCtaLabel,
        Translated<String> applyLabel, List<Role> roles) implements Section {

    /** The stable section key for the open-roles list. */
    public static final String KEY = "careersRoles";

    public CareersRoles {
        roles = roles == null ? List.of() : List.copyOf(roles);
    }

    /** One opening. {@code employmentType} is free text ("Full-time", "Full-time · shifts"). */
    public record Role(boolean visible, Translated<String> title, Translated<String> team,
            Translated<String> location, Translated<String> employmentType, Translated<String> blurb) {
    }

    /** The built-in default roles band — shown, deliberately with no openings listed. */
    public static CareersRoles defaults() {
        return new CareersRoles(
                KEY,
                true,
                Translations.englishOnly("Open roles"),
                Translations.englishOnly("Where we need people"),
                Translations.englishOnly("Nothing open right now"),
                Translations.englishOnly(
                        "We have no advertised openings at the moment — but we would still rather hear from someone "
                                + "good than miss them. Tell us what you do and we will keep it on file properly, "
                                + "not in a black hole."),
                Translations.englishOnly("Introduce yourself"),
                Translations.of("Apply", "Bewerben", "Откликнуться", "Candidati", "Solliciteer", "Aplikuj",
                        "Відгукнутися", "Postular", "Reagovat", "Aplică", "Jelentkezem", "Postuler"),
                List.of());
    }
}
