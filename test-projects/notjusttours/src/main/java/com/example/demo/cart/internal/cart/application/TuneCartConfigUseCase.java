package com.example.demo.cart.internal.cart.application;

import com.example.demo.cart.internal.cart.domain.CartConfig;
import com.example.demo.cart.internal.cart.domain.CartConfigRepository;
import com.example.demo.shared.annotations.UseCase;
import com.example.demo.shared.domain.money.Money;
import org.springframework.transaction.annotation.Transactional;

/**
 * Tunes the cart limits and the on-request windows — appends a fresh {@link CartConfig} row (the newest is
 * the active one; the old rows stay as history, and the built-in default keeps serving until the first
 * tune). This is the write half of the promise {@code CartConfig}'s javadoc made all along: "the limits can
 * be tuned and stored per deployment".
 */
@UseCase
public class TuneCartConfigUseCase {

    private final CartConfigRepository configs;

    TuneCartConfigUseCase(CartConfigRepository configs) {
        this.configs = configs;
    }

    public record Command(int maxElements, int maxExcursionItems, int maxTransferItems, Money maxValue,
            int holdMinutes, int requestAnswerHours, int payAfterConfirmationHours) {
    }

    @Transactional
    public CartConfig execute(Command command) {
        return configs.save(CartConfig.of(command.maxElements(), command.maxExcursionItems(),
                command.maxTransferItems(), command.maxValue(), command.holdMinutes(),
                command.requestAnswerHours(), command.payAfterConfirmationHours()));
    }
}
