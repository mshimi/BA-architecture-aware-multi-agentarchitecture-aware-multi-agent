package com.example.demo.currency;

import com.example.demo.shared.domain.money.Currency;

/**
 * Use case: manage a currency's activation (activate / deactivate).
 */
public interface ManageActivationUseCase {

    void execute(Command command);

    /** A currency activation command. Sealed so handlers can exhaustively {@code switch}. */
    sealed interface Command {
        /** The currency the command targets. */
        Currency code();
    }

    /** Activate a currency so it can be selected / displayed. */
    record Activate(Currency code) implements Command {
    }

    /** Deactivate a currency. */
    record Deactivate(Currency code) implements Command {
    }
}