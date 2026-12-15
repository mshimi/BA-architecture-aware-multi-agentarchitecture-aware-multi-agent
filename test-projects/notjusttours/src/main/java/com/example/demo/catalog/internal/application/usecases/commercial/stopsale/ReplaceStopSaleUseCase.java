package com.example.demo.catalog.internal.application.usecases.commercial.stopsale;

import com.example.demo.catalog.internal.application.usecases.commercial.CommercialsUseCase;
import com.example.demo.catalog.internal.domain.commercials.CommercialsException;
import com.example.demo.catalog.internal.domain.commercials.ExcursionCommercials;
import com.example.demo.catalog.internal.domain.commercials.ExcursionCommercialsRepository;
import com.example.demo.catalog.internal.domain.commercials.stopsale.StopSaleInput;
import com.example.demo.shared.annotations.UseCase;
import com.example.demo.shared.domain.Result;
import java.util.UUID;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.transaction.annotation.Transactional;

/**
 * The UI's "edit stop-sale", honouring immutability: lift the ACTIVE target and add the corrected one in one
 * transaction (see {@link com.example.demo.catalog.internal.application.usecases.commercial.pricing
 * .ReplacePriceRuleUseCase} for the contract's rationale). Returns the new id.
 */
@UseCase
public class ReplaceStopSaleUseCase extends CommercialsUseCase<ReplaceStopSaleUseCase.Command, UUID> {

    public ReplaceStopSaleUseCase(ExcursionCommercialsRepository repo, ApplicationEventPublisher events) {
        super(repo, events);
    }

    public record Command(UUID excursionId, UUID stopSaleId, StopSaleInput input) {
    }

    @Override
    @Transactional
    public Result<UUID, CommercialsException> execute(Command command) {
        try {
            ExcursionCommercials commercials = getById(command.excursionId());
            UUID newStopSaleId = commercials.replaceStopSale(command.stopSaleId(), command.input());
            save(commercials);
            return Result.success(newStopSaleId);
        } catch (CommercialsException ex) {
            return Result.failure(ex);
        }
    }
}
