package com.example.demo.catalog.internal.domain.excursion.content;

import com.example.demo.catalog.internal.domain.excursion.ExcursionException;
import com.example.demo.language.Language;
import com.example.demo.shared.domain.i18n.Translated;
import java.io.Serializable;
import java.util.EnumMap;
import java.util.Map;
import java.util.Objects;
import java.util.Set;

/**
 * Where guests meet for an {@link Excursion}: a per-language {@link Description} of the pickup / meeting
 * location plus a language-neutral {@link Address} (not translated). A standalone value object with an
 * {@link #of} factory (mirroring {@link Title}); a part of {@link ExcursionContent}.
 */
public record MeetingPoint(Translated<Description> description, Address address) implements Serializable, Localized {

    public MeetingPoint {
        Objects.requireNonNull(description, "description must not be null");
        Objects.requireNonNull(address, "address must not be null");
    }

    /** The languages the meeting-point description is translated in (the address is language-neutral). */
    @Override
    public Set<Language> getLanguages() {
        return description.raw().keySet();
    }

    /**
     * Build a {@link MeetingPoint} from the per-language descriptions and the address: each description
     * {@code String} becomes a validated {@link Description}, and the address a validated {@link Address}. Used
     * to (re)build the meeting point on create / update.
     */
    public static MeetingPoint of(Translated<String> descriptions, String address) {
        Objects.requireNonNull(descriptions, "descriptions must not be null");
        Map<Language, Description> mapped = new EnumMap<>(Language.class);
        descriptions.raw().forEach((language, value) -> mapped.put(language, new Description(value)));
        return new MeetingPoint(new Translated<>(mapped), new Address(address));
    }

    /**
     * The meeting-point description for a single language — required, non-blank, and at most
     * {@link #MAX_LENGTH} characters.
     */
    public record Description(String value) implements Serializable {

        /** Maximum length of a meeting-point description, in characters. */
        public static final int MAX_LENGTH = 500;

        public Description {
            Objects.requireNonNull(value, "description must not be null");
            if (value.isBlank()) {
                throw new ExcursionException.InvalidContent("description must not be blank");
            }
            if (value.length() > MAX_LENGTH) {
                throw new ExcursionException.InvalidContent("description must not exceed " + MAX_LENGTH + " characters");
            }
        }
    }

    /**
     * The meeting-point address (not translated) — required, non-blank, and at most {@link #MAX_LENGTH}
     * characters.
     */
    public record Address(String value) implements Serializable {

        /** Maximum length of an address, in characters. */
        public static final int MAX_LENGTH = 250;

        public Address {
            Objects.requireNonNull(value, "address must not be null");
            if (value.isBlank()) {
                throw new ExcursionException.InvalidContent("address must not be blank");
            }
            if (value.length() > MAX_LENGTH) {
                throw new ExcursionException.InvalidContent("address must not exceed " + MAX_LENGTH + " characters");
            }
        }
    }
}