package com.example.demo.language;

/**
 * Use case: register a new supported language.
 *
 * <p>Handles {@link LanguageCommands.LanguageRegistration}.
 */
public interface RegisterLanguageUseCase {

    void execute(LanguageCommands.LanguageRegistration command);
}