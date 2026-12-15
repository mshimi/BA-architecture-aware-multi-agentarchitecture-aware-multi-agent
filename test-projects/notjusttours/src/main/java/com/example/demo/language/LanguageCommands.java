package com.example.demo.language;

/**
 * Commands accepted by the {@code language} use cases (write side of CQRS).
 *
 * <p>Organised into groups so each use case can accept only the command type it handles:
 * <ul>
 *   <li>{@link ServiceCommand} — service activation / deactivation</li>
 *   <li>{@link WebCommand} — web activation / deactivation</li>
 *   <li>{@link RequiredCommand} — marking / unmarking a language as required</li>
 *   <li>{@link LanguageRegistration} — registering a new language</li>
 * </ul>
 *
 * <p>Sealed throughout, so handlers can exhaustively {@code switch} over a group. Every command
 * targets a single {@link Language}.
 */
public sealed interface LanguageCommands {

    /** The language the command targets. */
    Language code();

    /** Commands that manage service-side (booking) activation. */
    sealed interface ServiceCommand extends LanguageCommands {
    }

    /** Commands that manage public web (language switcher) activation. */
    sealed interface WebCommand extends LanguageCommands {
    }

    /** Commands that manage whether a language is required (mandatory content). */
    sealed interface RequiredCommand extends LanguageCommands {
    }

    /** Register a new supported language. */
    record LanguageRegistration(Language code, int sortOrder, String createdBy) implements LanguageCommands {
    }

    /** Activate a language for service-side (booking) flows. */
    record ServiceActivation(Language code) implements ServiceCommand {
    }

    /** Deactivate a language for service-side (booking) flows. */
    record ServiceDeactivation(Language code) implements ServiceCommand {
    }

    /** Activate a language for the public web language switcher. */
    record WebActivation(Language code) implements WebCommand {
    }

    /** Deactivate a language for the public web language switcher. */
    record WebDeactivation(Language code) implements WebCommand {
    }

    /** Mark a language as required (allowed only while it is enabled for service). */
    record MarkRequired(Language code) implements RequiredCommand {
    }

    /** Unmark a language as required (not allowed while it is enabled for web). */
    record UnmarkRequired(Language code) implements RequiredCommand {
    }
}