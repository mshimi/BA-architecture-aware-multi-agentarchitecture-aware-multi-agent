package com.example.demo.language;

/**
 * Use case: manage a language's web activation (activate / deactivate for the public web switcher).
 *
 * <p>Handles {@link LanguageCommands.WebActivation} and {@link LanguageCommands.WebDeactivation}.
 *
 * <p><strong>Operational order — backfill before activating.</strong> Web-activating a language also
 * marks it required, and the {@code @RequiredLanguages} validators across the platform resolve the
 * required set live: from the moment this commits, every save of any admin input carrying a
 * required-translated field starts failing validation until that field has a translation in the new
 * language — including edits that don't touch the field, because inputs are wholesale replacements.
 * Backfill translations first, then activate; the admin UI should warn before the toggle.
 */
public interface ManageWebActivationUseCase {

    void execute(LanguageCommands.WebCommand command);
}