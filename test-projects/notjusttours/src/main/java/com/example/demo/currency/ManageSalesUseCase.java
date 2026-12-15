package com.example.demo.currency;

import com.example.demo.shared.domain.money.Currency;

/**
 * Use case: manage a currency's client-facing sales availability (enable / disable for sales).
 */
public interface ManageSalesUseCase {

    void execute(Command command);

    /** A currency sales command. Sealed so handlers can exhaustively {@code switch}. */
    sealed interface Command {
        /** The currency the command targets. */
        Currency code();
    }

    /** Make a currency client-facing (shown in the public currency switcher). */
    record Enable(Currency code) implements Command {
    }

    /** Restrict a currency to cost/supplier use only (hidden from the public switcher). */
    record Disable(Currency code) implements Command {
    }
}