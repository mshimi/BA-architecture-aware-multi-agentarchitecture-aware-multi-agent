package com.example.demo.getyourguide.internal.application.usecases;

import com.example.demo.getyourguide.internal.application.usecases.UseCaseContract.AdminContext;
import com.example.demo.getyourguide.internal.application.usecases.UseCaseContract.Failure;
import com.example.demo.getyourguide.internal.application.usecases.UseCaseContract.OptionView;
import com.example.demo.getyourguide.internal.application.usecases.UseCaseContract.ReadinessReport;
import com.example.demo.getyourguide.internal.domain.product.OptionConfiguration;
import com.example.demo.shared.domain.Result;
import java.util.UUID;

/**
 * UC-04 - Replace an option configuration through the product aggregate.
 *
 * <p>Validate source-compatible attendance, language, ticket categories, inventory binding
 * and booking terms, then atomically replace configuration. Inherit source departures
 * or restrict their starting times/date windows; never invent unsupported departures.
 * Select exactly one pricing mode: Managed complete retail prices including transfer,
 * or FromSource complete costs with selected markup/commission calculation. Never silently switch
 * modes or add transfer/markup twice. Dated source quoting, FX, tiers and reconciliation tolerance
 * remain open decisions. Increment revision only for a real change. Existing commitments
 * retain snapshots. Material source/attendance changes to used options require a new
 * identity; invalidating edits require explicit disablement.
 *
 * <p>Complete-configuration contract only. The schedule section is implemented separately by
 * ConfigureOptionScheduleUseCase; pricing by ConfigureOptionPricingUseCase, preserving other sections. Remaining configuration validation
 * and full replacement handling are deferred.
 * See the module's docs/use-cases.md, UC-04.
 */
public interface ConfigureOptionUseCase {

    Result<Response, Failure> execute(Command command);

    /** Desired complete configuration; edits use the owning product version. */
    record Command(AdminContext context, UUID productId, UUID optionId,
                   long expectedVersion, OptionConfiguration configuration) {}

    /** Saved option revision and configuration findings. */
    record Response(long productVersion, OptionView option, ReadinessReport readiness) {}
}

