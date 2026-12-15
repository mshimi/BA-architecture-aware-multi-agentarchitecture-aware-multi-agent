package com.example.demo.cart.internal.cart.web;

import com.example.demo.cart.internal.cart.application.TuneCartConfigUseCase;
import com.example.demo.cart.internal.cart.domain.CartConfig;
import com.example.demo.cart.internal.cart.domain.CartConfigRepository;
import com.example.demo.shared.domain.money.Currency;
import com.example.demo.shared.domain.money.Money;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import java.math.BigDecimal;
import java.time.Instant;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * The cart limits and on-request windows ({@code /api/admin/cart-config}, ROLE_ADMIN via the global admin
 * rule). GET serves the active configuration (the built-in default until the first tune); PUT appends a
 * fresh row that becomes active immediately — old rows stay as history, so "who changed the limits when"
 * is always answerable.
 */
@RestController
@RequestMapping("/api/admin/cart-config")
class CartConfigAdminController {

    private final CartConfigRepository configs;
    private final TuneCartConfigUseCase tune;

    CartConfigAdminController(CartConfigRepository configs, TuneCartConfigUseCase tune) {
        this.configs = configs;
        this.tune = tune;
    }

    @GetMapping
    CartConfigView active() {
        return CartConfigView.of(configs.findActiveOrDefault());
    }

    @PutMapping
    CartConfigView tune(@Valid @RequestBody TuneRequest request) {
        return CartConfigView.of(tune.execute(new TuneCartConfigUseCase.Command(
                request.maxElements(), request.maxExcursionItems(), request.maxTransferItems(),
                Money.of(request.maxValueAmount(), request.maxValueCurrency()),
                request.holdMinutes(), request.requestAnswerHours(), request.payAfterConfirmationHours())));
    }

    /** Windows bounded like the per-request accept dialog's (1–720h — a month is already generous). */
    record TuneRequest(
            @Min(1) @Max(200) int maxElements,
            @Min(1) @Max(200) int maxExcursionItems,
            @Min(1) @Max(200) int maxTransferItems,
            @NotNull @jakarta.validation.constraints.DecimalMin("0.01") BigDecimal maxValueAmount,
            @NotNull Currency maxValueCurrency,
            @Min(1) @Max(1440) int holdMinutes,
            @Min(1) @Max(720) int requestAnswerHours,
            @Min(1) @Max(720) int payAfterConfirmationHours) {
    }

    record CartConfigView(int maxElements, int maxExcursionItems, int maxTransferItems,
            BigDecimal maxValueAmount, Currency maxValueCurrency, int holdMinutes,
            int requestAnswerHours, int payAfterConfirmationHours, Instant createdAt) {

        static CartConfigView of(CartConfig config) {
            return new CartConfigView(config.maxElements(), config.maxExcursionItems(),
                    config.maxTransferItems(), config.maxValue().amount(), config.maxValue().currency(),
                    config.holdMinutes(), config.requestAnswerHours(), config.payAfterConfirmationHours(),
                    config.createdAt());
        }
    }
}
