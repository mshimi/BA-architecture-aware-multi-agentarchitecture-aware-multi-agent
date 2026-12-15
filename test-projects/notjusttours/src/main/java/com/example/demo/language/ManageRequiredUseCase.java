package com.example.demo.language;

/**
 * Use case: manage whether a language is required (mandatory content).
 *
 * <p>Handles {@link LanguageCommands.MarkRequired} and {@link LanguageCommands.UnmarkRequired}. The
 * aggregate enforces the rules — a language can be required only while enabled for service, and cannot be
 * unmarked while enabled for web (a web language is always required).
 *
 * <p><strong>Operational order — backfill before marking.</strong> The {@code @RequiredLanguages}
 * validators resolve the required set live, so marking a language required immediately hardens
 * validation platform-wide: content that saved fine before starts failing until its translations are
 * backfilled. Backfill first, then mark; the admin UI should warn before the toggle.
 */
public interface ManageRequiredUseCase {

    void execute(LanguageCommands.RequiredCommand command);
}
