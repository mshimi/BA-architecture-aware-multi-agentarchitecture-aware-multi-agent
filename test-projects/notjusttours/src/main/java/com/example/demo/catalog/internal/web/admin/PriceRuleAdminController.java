package com.example.demo.catalog.internal.web.admin;

import com.example.demo.catalog.internal.application.usecases.commercial.pricing.IntroducePriceRuleUseCase;
import com.example.demo.catalog.internal.application.usecases.commercial.pricing.ReplacePriceRuleUseCase;
import com.example.demo.catalog.internal.application.usecases.commercial.pricing.RetirePriceRuleUseCase;
import com.example.demo.catalog.internal.web.CommercialsEdits;
import com.example.demo.catalog.internal.web.inputs.IntroducePriceRuleRequest;
import jakarta.validation.Valid;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * Admin API for an excursion's price rules ({@code /api/admin/excursions/{id}/commercials/price-rules};
 * ROLE_ADMIN): POST to introduce a rule (built in the excursion's type + currency), DELETE to retire one by id,
 * PUT to replace one — the UI's "edit", which retires the target and creates the corrected rule in one
 * transaction (rows stay immutable; replacing an already-retired rule is 409). Domain failures are mapped by
 * {@code CommercialsExceptionAdvice}.
 */
@RestController
@RequestMapping("/api/admin/excursions/{id}/commercials/price-rules")
class PriceRuleAdminController {

    private final IntroducePriceRuleUseCase introducePriceRule;
    private final RetirePriceRuleUseCase retirePriceRule;
    private final ReplacePriceRuleUseCase replacePriceRule;

    PriceRuleAdminController(IntroducePriceRuleUseCase introducePriceRule, RetirePriceRuleUseCase retirePriceRule,
            ReplacePriceRuleUseCase replacePriceRule) {
        this.introducePriceRule = introducePriceRule;
        this.retirePriceRule = retirePriceRule;
        this.replacePriceRule = replacePriceRule;
    }

    @PostMapping
    ResponseEntity<PriceRuleCreatedResponse> introduce(
            @PathVariable UUID id, @Valid @RequestBody IntroducePriceRuleRequest request) {
        UUID ruleId = CommercialsEdits.orThrow(introducePriceRule.execute(
                new IntroducePriceRuleUseCase.Command(id, CommercialsEdits.toPriceRuleInput(request))));
        return ResponseEntity.status(HttpStatus.CREATED).body(new PriceRuleCreatedResponse(ruleId.toString()));
    }

    @PutMapping("/{ruleId}")
    ResponseEntity<PriceRuleCreatedResponse> replace(@PathVariable UUID id, @PathVariable UUID ruleId,
            @Valid @RequestBody IntroducePriceRuleRequest request) {
        UUID newRuleId = CommercialsEdits.orThrow(replacePriceRule.execute(
                new ReplacePriceRuleUseCase.Command(id, ruleId, CommercialsEdits.toPriceRuleInput(request))));
        return ResponseEntity.ok(new PriceRuleCreatedResponse(newRuleId.toString()));
    }

    @DeleteMapping("/{ruleId}")
    ResponseEntity<Void> retire(@PathVariable UUID id, @PathVariable UUID ruleId) {
        return CommercialsEdits.noContent(retirePriceRule.execute(new RetirePriceRuleUseCase.Command(id, ruleId)));
    }

    /** Success body: the id of the newly introduced price rule. */
    record PriceRuleCreatedResponse(String ruleId) {
    }
}
