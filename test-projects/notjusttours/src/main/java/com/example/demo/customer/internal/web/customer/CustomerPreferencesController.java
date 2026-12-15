package com.example.demo.customer.internal.web.customer;

import com.example.demo.customer.internal.application.ChangePreferredLanguageUseCase;
import com.example.demo.language.Language;
import com.example.demo.shared.web.CurrentCustomer;
import com.example.demo.shared.web.CustomerPrincipal;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import java.util.Locale;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/**
 * The customer's own profile preferences ({@code /api/customer/preferences}, ROLE_CUSTOMER via the global
 * customer rule).
 *
 * <p>The profile changed is always the authenticated caller's — {@link CurrentCustomer} supplies the id and no
 * endpoint here accepts one, so a customer cannot reach another's profile whatever they send. The annotation is
 * {@code shared}'s twin of the {@code security} one: {@code security} reads this module for the session
 * response's locale block, so importing it back would be a module cycle.
 *
 * <p>Error mapping is the app-wide {@code shared/web} advice's: an unsupported or switched-off language, and an
 * id with no profile, both surface as {@code 400 INVALID_INPUT}.
 */
@RestController
@RequestMapping("/api/customer/preferences")
class CustomerPreferencesController {

    private final ChangePreferredLanguageUseCase changeLanguage;

    CustomerPreferencesController(ChangePreferredLanguageUseCase changeLanguage) {
        this.changeLanguage = changeLanguage;
    }

    /**
     * Switch the language this customer is dealt with in — their emails and anything else the agency sends.
     *
     * <p>Refused with {@code 400} when the language is not one the storefront currently offers, rather than
     * accepted and quietly ignored: a customer who is told "saved" and then keeps receiving English has no way
     * to tell that the setting never took.
     *
     * <p>This is the deliberate counterpart to the {@code lang} cookie. The cookie is what the visitor is
     * <em>reading right now</em> and changes as they click around; this is what they told us to <em>keep</em>.
     */
    @PostMapping("/language")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void changeLanguage(@CurrentCustomer CustomerPrincipal customer,
            @Valid @RequestBody ChangeLanguageRequest request) {
        changeLanguage.execute(customer.id(), parse(request.language()));
    }

    /**
     * The request's code as a {@link Language}, accepting {@code de} and {@code de-DE} alike. An unknown code is
     * rejected with the same message an inactive one gets from the use case: from the caller's side both mean
     * "not a language you may choose", and separating them only advertises which codes exist.
     */
    private static Language parse(String code) {
        String value = code.trim();
        int separator = value.indexOf('-');
        String primary = (separator > 0 ? value.substring(0, separator) : value).toLowerCase(Locale.ROOT);
        try {
            return Language.fromCode(primary);
        } catch (IllegalArgumentException unsupported) {
            throw new IllegalArgumentException("language is not available on the storefront: " + code);
        }
    }

    /**
     * @param language the language code — an IETF tag ({@code de}, {@code de-DE}); must be active for the web.
     */
    record ChangeLanguageRequest(@NotBlank String language) {
    }
}
