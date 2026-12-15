package com.example.demo.content.internal.domain.pages.companypage;

import com.example.demo.content.internal.domain.pages.Section;
import java.util.List;

/**
 * The company's public social profiles. Stable {@link #key()} is {@code "socials"}.
 *
 * <p>Here rather than on the footer because that is what they are: a profile is part of how the company is reachable,
 * alongside the WhatsApp number, the support address and the logos — not a property of the one component that
 * happens to render them today. Anything else that wants to link them (a share card, an email signature, a second
 * surface in the footer) reads the same list, and there is one place to correct a handle.
 *
 * <p>No translatable field. A profile is a URL and a network name; neither is a phrase, which is also why this is
 * the part of the footer that stayed content when its wording moved to the storefront's translation catalogues.
 */
public record CompanySocials(String key, boolean visible, List<Profile> profiles) implements Section {

    /** The stable section key for the company's social profiles. */
    public static final String KEY = "socials";

    public CompanySocials {
        profiles = profiles == null ? List.of() : List.copyOf(profiles);
    }

    /**
     * One profile. {@code network} is a key the storefront draws an icon for ({@code instagram}, {@code facebook},
     * {@code twitter}, {@code tiktok}, {@code youtube}); {@code href} is the profile URL.
     */
    public record Profile(boolean visible, String network, String href) {
    }

    /**
     * The built-in default — every profile switched <strong>off</strong>. The shipped hrefs are bare domains with no
     * account name in them, and an icon that leads to instagram.com's front page is worse than no icon at all. They
     * are listed rather than omitted so an admin fills a handle in and flips a switch, instead of having to know
     * which networks the storefront can draw.
     */
    public static CompanySocials defaults() {
        return new CompanySocials(KEY, true, List.of(
                new Profile(false, "instagram", "https://instagram.com/"),
                new Profile(false, "facebook", "https://facebook.com/"),
                new Profile(false, "twitter", "https://twitter.com/"),
                new Profile(false, "tiktok", "https://tiktok.com/"),
                new Profile(false, "youtube", "https://youtube.com/")));
    }
}
