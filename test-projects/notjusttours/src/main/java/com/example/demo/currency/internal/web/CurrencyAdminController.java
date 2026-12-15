package com.example.demo.currency.internal.web;

import com.example.demo.currency.CurrencyAdminQueries;
import com.example.demo.currency.CurrencyException;
import com.example.demo.currency.CurrencyView;
import com.example.demo.currency.DesignateBaseCurrencyUseCase;
import com.example.demo.currency.ManageActivationUseCase;
import com.example.demo.currency.ManageSalesUseCase;
import com.example.demo.currency.RegisterCurrencyUseCase;
import com.example.demo.currency.UpdateExchangeRateUseCase;
import com.example.demo.currency.internal.infrastructure.CurrencyFrontendRevalidator;
import com.example.demo.shared.domain.money.Currency;
import com.example.demo.shared.web.ApiProblem;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * Admin API for managing supported currencies ({@code /api/admin/currencies}; restricted to
 * {@code ROLE_ADMIN} by {@code AdminApiRules}). Exposes the {@code currency} module's use cases — register,
 * activate/deactivate, enable/disable for sales, designate the base, set the exchange rate — plus the admin
 * read side ({@link CurrencyAdminQueries}). The path {@code {code}} is the ISO 4217 code (e.g. {@code usd}).
 *
 * <p>Needs no principal: registration carries no audit actor, and {@code /api/admin/**} already guarantees
 * the caller is an admin. Rule violations surface as {@link CurrencyException}s, mapped to HTTP statuses
 * below; an unknown code is a 400.
 */
@RestController
@RequestMapping("/api/admin/currencies")
class CurrencyAdminController {

    private final CurrencyAdminQueries adminQueries;
    private final RegisterCurrencyUseCase register;
    private final ManageActivationUseCase activation;
    private final ManageSalesUseCase sales;
    private final DesignateBaseCurrencyUseCase designateBase;
    private final UpdateExchangeRateUseCase updateRate;
    private final CurrencyFrontendRevalidator frontendRevalidator;

    CurrencyAdminController(CurrencyAdminQueries adminQueries, RegisterCurrencyUseCase register,
                            ManageActivationUseCase activation, ManageSalesUseCase sales,
                            DesignateBaseCurrencyUseCase designateBase, UpdateExchangeRateUseCase updateRate,
                            CurrencyFrontendRevalidator frontendRevalidator) {
        this.adminQueries = adminQueries;
        this.register = register;
        this.activation = activation;
        this.sales = sales;
        this.designateBase = designateBase;
        this.updateRate = updateRate;
        this.frontendRevalidator = frontendRevalidator;
    }

    /** The currencies registered in the database, ordered by code. */
    @GetMapping
    List<CurrencyResponse> list() {
        return adminQueries.getAllInDb().stream().map(CurrencyAdminController::toResponse).toList();
    }

    /**
     * Manually bust the frontend's cached currency list — the same webhook every currency change fires
     * automatically, for when the frontend's cache is stale for any other reason (a redeploy, a missed
     * webhook). 204 when the frontend acknowledged; 409 when the frontend integration is not configured;
     * 502 when the webhook call failed.
     */
    @PostMapping("/revalidate-frontend")
    ResponseEntity<?> revalidateFrontend() {
        CurrencyFrontendRevalidator.Outcome outcome = frontendRevalidator.revalidate();
        return switch (outcome.status()) {
            case REVALIDATED -> ResponseEntity.noContent().build();
            case NOT_CONFIGURED ->
                    ApiProblem.response(HttpStatus.CONFLICT, "REVALIDATION_NOT_CONFIGURED", outcome.detail());
            case FAILED ->
                    ApiProblem.response(HttpStatus.BAD_GATEWAY, "FRONTEND_REVALIDATION_FAILED", outcome.detail());
        };
    }

    /** Supported currencies not yet registered — the candidates an admin can add. */
    @GetMapping("/registerable")
    List<RegisterableResponse> registerable() {
        return adminQueries.getRegisterable().stream()
                .map(currency -> new RegisterableResponse(currency.code(), currency.symbol(), currency.fractionDigits()))
                .toList();
    }

    /** Register a new supported currency (inactive, non-base, non-sales until activated). */
    @PostMapping
    ResponseEntity<Void> register(@RequestBody RegisterCurrencyRequest request) {
        register.execute(new RegisterCurrencyUseCase.Command(Currency.fromCode(request.code())));
        return ResponseEntity.status(HttpStatus.CREATED).build();
    }

    /** Activate / deactivate a currency. */
    @PutMapping("/{code}/activation")
    ResponseEntity<Void> setActivation(@PathVariable String code, @RequestBody ActivationRequest request) {
        Currency currency = Currency.fromCode(code);
        activation.execute(request.active()
                ? new ManageActivationUseCase.Activate(currency)
                : new ManageActivationUseCase.Deactivate(currency));
        return ResponseEntity.noContent().build();
    }

    /** Enable / disable a currency for client-facing sales (the public currency switcher). */
    @PutMapping("/{code}/sales")
    ResponseEntity<Void> setSales(@PathVariable String code, @RequestBody ActivationRequest request) {
        Currency currency = Currency.fromCode(code);
        sales.execute(request.active()
                ? new ManageSalesUseCase.Enable(currency)
                : new ManageSalesUseCase.Disable(currency));
        return ResponseEntity.noContent().build();
    }

    /**
     * Designate this currency as the single base, demoting whichever was base before. The optional
     * body carries replacement rates against the NEW base ({@code {"rates": {"USD": 1.08}}} — 1 new
     * base unit = rate units of that currency); members given a rate keep their active/sales state,
     * members without one are deactivated until their rate is re-entered.
     */
    @PutMapping("/{code}/base")
    ResponseEntity<Void> designateBase(@PathVariable String code,
            @RequestBody(required = false) RebaseRequest request) {
        Map<Currency, BigDecimal> rates = request == null || request.rates() == null ? Map.of() : request.rates();
        designateBase.execute(new DesignateBaseCurrencyUseCase.Command(Currency.fromCode(code), rates));
        return ResponseEntity.noContent().build();
    }

    /**
     * Set / update this currency's exchange rate against the current base currency.
     *
     * <p>Direction: {@code 1 unit of the base = rateToBase units of this currency}. Worked example:
     * base EUR, {@code PUT /usd/rate {"rateToBase": 1.08}} ⇒ 1 EUR = 1.08 USD. The admin UI must
     * spell this out next to the input — the reciprocal (0.926) is plausible enough to survive a
     * glance and would invert every converted price on the platform.
     */
    @PutMapping("/{code}/rate")
    ResponseEntity<Void> setRate(@PathVariable String code, @RequestBody ExchangeRateRequest request) {
        updateRate.execute(new UpdateExchangeRateUseCase.Command(Currency.fromCode(code), request.rateToBase()));
        return ResponseEntity.noContent().build();
    }

    /**
     * A currency domain-rule violation. One handler over the sealed supertype — the exhaustive switch
     * below is compiler-checked against the sealed set, so a new variant fails compilation here
     * instead of silently bypassing an annotation list maintained by hand.
     */
    @ExceptionHandler(CurrencyException.class)
    ResponseEntity<ProblemDetail> onCurrencyError(CurrencyException error) {
        return switch (error) {
            case CurrencyException.ExchangeRateRequired e ->
                    error(HttpStatus.UNPROCESSABLE_ENTITY, "EXCHANGE_RATE_REQUIRED", e.getMessage());
            case CurrencyException.CurrencyNotActive e ->
                    error(HttpStatus.CONFLICT, "CURRENCY_NOT_ACTIVE", e.getMessage());
            case CurrencyException.BaseCurrencyCannotBeDeactivated e ->
                    error(HttpStatus.CONFLICT, "BASE_CANNOT_BE_DEACTIVATED", e.getMessage());
            case CurrencyException.BaseCurrencyRateIsFixed e ->
                    error(HttpStatus.CONFLICT, "BASE_RATE_FIXED", e.getMessage());
            case CurrencyException.NoBaseCurrencyDesignated e ->
                    error(HttpStatus.CONFLICT, "NO_BASE_CURRENCY", e.getMessage());
            case CurrencyException.MultipleBaseCurrencies e ->
                    error(HttpStatus.INTERNAL_SERVER_ERROR, "CURRENCY_DATA_CORRUPT", e.getMessage());
        };
    }

    private static ResponseEntity<ProblemDetail> error(HttpStatus status, String code, String message) {
        return ApiProblem.response(status, code, message);
    }

    private static CurrencyResponse toResponse(CurrencyView.Detail detail) {
        Currency code = detail.code();
        return new CurrencyResponse(code.code(), code.symbol(), code.symbolPosition().name(), code.fractionDigits(),
                detail.active(), detail.base(), detail.sales(), detail.rateToBase(), detail.rateUpdatedAt());
    }

    /** {@code rateUpdatedAt}: when the rate was last set (rates are manual-only, so age = staleness). */
    record CurrencyResponse(String code, String symbol, String symbolPosition, int fractionDigits,
                            boolean active, boolean base, boolean sales, BigDecimal rateToBase,
                            Instant rateUpdatedAt) {
    }

    record RegisterableResponse(String code, String symbol, int fractionDigits) {
    }

    record RegisterCurrencyRequest(String code) {
    }

    record ActivationRequest(boolean active) {
    }

    record ExchangeRateRequest(BigDecimal rateToBase) {
    }

    /** Optional PUT /{code}/base body — replacement rates against the new base, keyed by ISO code. */
    record RebaseRequest(Map<Currency, BigDecimal> rates) {
    }

}
