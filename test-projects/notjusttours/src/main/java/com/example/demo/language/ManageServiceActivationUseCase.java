package com.example.demo.language;

/**
 * Use case: manage a language's service activation (activate / deactivate for booking flows).
 *
 * <p>Handles {@link LanguageCommands.ServiceActivation} and {@link LanguageCommands.ServiceDeactivation}.
 */
public interface ManageServiceActivationUseCase {

    void execute(LanguageCommands.ServiceCommand command);
}