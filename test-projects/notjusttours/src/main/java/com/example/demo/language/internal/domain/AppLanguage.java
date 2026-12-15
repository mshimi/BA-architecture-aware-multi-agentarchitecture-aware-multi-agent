package com.example.demo.language.internal.domain;

import com.example.demo.language.Language;
import com.example.demo.language.LanguageEvent;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;
import lombok.AccessLevel;
import lombok.NoArgsConstructor;
import org.springframework.data.domain.AbstractAggregateRoot;

/**
 * Aggregate root for a supported platform language. Ported from the Go
 * {@code internationalisation/domain.Language} struct.
 *
 * <p>The {@code code} column of the Go struct becomes the {@link Language} enum used as this
 * aggregate's {@code @Id}. The enum already carries the immutable descriptive attributes
 * (English name, native name, locale, flag emoji, text direction), so those are <em>derived</em>
 * from the id rather than stored as duplicate columns. Only the mutable, per-deployment state
 * (activation flags, sort order, audit timestamps) is persisted here.
 */
@Entity
@Table(name = "languages")
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class AppLanguage extends AbstractAggregateRoot<AppLanguage> {

    /** Identity — the supported language. Replaces the Go {@code code} primary key. */
    @Id
    @Enumerated(EnumType.STRING)
    private Language code;

    /** Shown in the public language switcher / services flows. */
    private boolean enabledForWeb;

    /** Available for service-side (booking) flows. */
    private boolean enabledForService;

    /**
     * Whether this language is mandatory (e.g. content must be provided in it). Invariant:
     * {@code required} can be true only while {@link #enabledForService} is true (so disabling service
     * forces it false), and while {@link #enabledForWeb} is true it is forced true (a web language is
     * always required). It may, however, be true with web off — i.e. {@code web=false, required=true} is
     * a valid state as long as service is on. Nullable for {@code ddl-auto} safety — a column added to
     * pre-existing rows is null, treated as {@code false} (see {@link #isRequired()}).
     */
    private Boolean required;

    /** Ordering within the language switcher. */
    private int sortOrder;

    private Instant createdAt;

    private Instant updatedAt;

    /**
     * Registers a language with sensible defaults: inactive everywhere until an admin
     * activates it (mirrors the Go migrations that seed new languages as inactive).
     */
    public static AppLanguage register(Language code, int sortOrder, String createdBy) {
        AppLanguage language = new AppLanguage(code, sortOrder);
        language.registerEvent(new LanguageEvent.Registered(code, createdBy));
        return language;
    }

    private AppLanguage(Language code, int sortOrder) {
        Instant now = Instant.now();
        this.code = code;
        this.sortOrder = sortOrder;
        this.createdAt = now;
        this.updatedAt = now;
        this.enabledForService = false;
        this.enabledForWeb = false;
        this.required = false;
    }

    /** Makes the language available for service-side (booking) flows. */
    public void activateForService() {
        if (enabledForService) {
            return;
        }
        this.enabledForService = true;
        touch();
        registerEvent(new LanguageEvent.EnabledForService(code));
    }

    /**
     * Makes the language visible in the public web language switcher. A web language is always required,
     * so this also forces {@code required} on.
     *
     * @throws IllegalStateException if the language is not active for services — web can only
     *                               be active while service is active.
     */
    public void activateForWeb() {
        if (enabledForWeb) {
            return;
        }
        if (!enabledForService) {
            throw new IllegalStateException(
                    "Language " + code + " cannot be activated for web while it is inactive for services");
        }
        this.enabledForWeb = true;
        touch();
        registerEvent(new LanguageEvent.EnabledForWeb(code));
        forceRequiredOn(); // web ⇒ required
    }

    /**
     * Hides the language from the public web language switcher. Leaves {@code required} as-is — a
     * language may stay required while off the web (it only needs service for that).
     */
    public void deactivateWeb() {
        if (!enabledForWeb) {
            return;
        }
        this.enabledForWeb = false;
        touch();
        registerEvent(new LanguageEvent.DisabledForWeb(code));
    }

    /**
     * Removes the language from service-side flows. Because web requires an active service,
     * this also cascades web off to keep the invariant intact.
     */
    public void deactivateService() {
        if (!enabledForService) {
            return;
        }
        boolean wasEnabledForWeb = enabledForWeb;
        this.enabledForService = false;
        this.enabledForWeb = false;
        clearRequired();
        touch();
        if (wasEnabledForWeb) {
            registerEvent(new LanguageEvent.DisabledForWeb(code));
        }
        registerEvent(new LanguageEvent.DisabledForService(code));
    }

    /**
     * Marks the language as required. Allowed only while it is enabled for service (required content
     * makes no sense for a language the platform doesn't serve).
     *
     * @throws IllegalStateException if the language is not enabled for service
     */
    public void markRequired() {
        if (isRequired()) {
            return;
        }
        if (!enabledForService) {
            throw new IllegalStateException(
                    "Language " + code + " can be required only while it is enabled for service");
        }
        this.required = true;
        touch();
        registerEvent(new LanguageEvent.MarkedRequired(code));
    }

    /**
     * Clears the required flag. Not allowed while the language is on the web — a web language is always
     * required; drop it from the web first.
     *
     * @throws IllegalStateException if the language is currently enabled for web
     */
    public void unmarkRequired() {
        if (!isRequired()) {
            return;
        }
        if (enabledForWeb) {
            throw new IllegalStateException(
                    "Language " + code + " is required while enabled for web; disable web before unmarking");
        }
        this.required = false;
        touch();
        registerEvent(new LanguageEvent.UnmarkedRequired(code));
    }

    /** Whether the language is currently required (null — an un-backfilled row — counts as false). */
    public boolean isRequired() {
        return Boolean.TRUE.equals(required);
    }

    /** Forces {@code required} on (a web language is always required). No-op if already required. */
    private void forceRequiredOn() {
        if (!isRequired()) {
            this.required = true;
            registerEvent(new LanguageEvent.MarkedRequired(code));
        }
    }

    /** Forces {@code required} off when service is removed (required ⇒ service). */
    private void clearRequired() {
        if (isRequired()) {
            this.required = false;
            registerEvent(new LanguageEvent.UnmarkedRequired(code));
        }
    }

    private void touch() {
        this.updatedAt = Instant.now();
    }
}
