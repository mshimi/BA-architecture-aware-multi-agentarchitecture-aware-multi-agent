package com.example.demo.getyourguide.internal.application.usecases;

import com.example.demo.getyourguide.internal.application.ports.InventoryChanges;
import com.example.demo.getyourguide.internal.application.usecases.UseCaseContract.*;
import com.example.demo.getyourguide.internal.domain.product.GygProduct;
import com.example.demo.getyourguide.internal.domain.shared.ChannelEnvironment;
import com.example.demo.shared.domain.Result;
import java.time.Clock;
import java.util.*;
import org.springframework.stereotype.Service;

/**
 * UC-08 and UC-09. Local sales intent on products and options, journaled and version-checked like every
 * other product command. Enabling asserts readiness and channel policy; disabling and archiving take a reason.
 * Every transition records a whole-pool inventory change so a future sender re-advertises the affected options.
 */
@Service
public class SalesLifecycleHandler implements EnableLocalSalesUseCase, DisableOrArchiveSalesUseCase {
    private final EditDraftProductHandler edits;
    private final InventoryChanges changes;
    private final Clock clock;

    public SalesLifecycleHandler(EditDraftProductHandler edits, InventoryChanges changes, Clock clock) {
        this.edits = edits; this.changes = changes; this.clock = clock;
    }

    @Override public Result<EnableLocalSalesUseCase.Response, Failure> execute(EnableLocalSalesUseCase.Command c) {
        if (c == null || c.target() == null || c.context() == null) return failure("Target and administrator context are required");
        var target = target(c.target());
        var optionId = target.optionId();
        var result = edits.edit(c.context(), target.productId(), c.expectedVersion(), "ENABLE_SALES", new Lifecycle(optionId, null), product -> {
            var environment = c.context().environment();
            var state = product.snapshot();
            if (optionId == null) {
                var readiness = SalesReadiness.product(environment, state);
                if (!readiness.ready()) throw new ProductCreationRejected(new Failure(FailureKind.NOT_READY, readiness.issues().getFirst().message(), readiness.issues()));
                product.enableSales(c.context().actorId(), clock.instant());
            } else {
                var option = state.options().stream().filter(o -> o.id().equals(optionId)).findFirst()
                        .orElseThrow(() -> new NoSuchElementException("Option not found in this product"));
                var readiness = SalesReadiness.option(environment, state, option);
                if (!readiness.ready()) throw new ProductCreationRejected(new Failure(FailureKind.NOT_READY,
                        "The option is not ready for sales: " + readiness.issues().getFirst().message(), readiness.issues()));
                product.enableOptionSales(optionId, c.context().actorId(), clock.instant());
            }
            recordChanges(environment, product, optionId);
            return true;
        });
        return result.fold(view -> Result.success(new EnableLocalSalesUseCase.Response(view, SalesReadiness.eligibility(view, optionId))), Result::failure);
    }

    @Override public Result<ProductView, Failure> execute(DisableOrArchiveSalesUseCase.Command c) {
        if (c == null || c.target() == null || c.context() == null || c.operation() == null) return failure("Target, operation and administrator context are required");
        var target = target(c.target());
        var optionId = target.optionId();
        var operation = c.operation() == Operation.DISABLE ? "DISABLE_SALES" : "ARCHIVE";
        return edits.edit(c.context(), target.productId(), c.expectedVersion(), operation, new Lifecycle(optionId, c.reason()), product -> {
            var actor = c.context().actorId();
            var now = clock.instant();
            switch (c.operation()) {
                case DISABLE -> { if (optionId == null) product.disableSales(c.reason(), actor, now); else product.disableOptionSales(optionId, c.reason(), actor, now); }
                case ARCHIVE -> { if (optionId == null) product.archive(c.reason(), actor, now); else product.archiveOption(optionId, c.reason(), actor, now); }
            }
            recordChanges(c.context().environment(), product, optionId);
            return true;
        });
    }

    /** One whole-pool change per pool bound by the affected option(s); a null date means "re-evaluate every date". */
    private void recordChanges(ChannelEnvironment environment, GygProduct product, UUID optionId) {
        var pools = new LinkedHashSet<UUID>();
        for (var option : product.snapshot().options()) {
            if (optionId != null && !option.id().equals(optionId)) continue;
            if (option.configuration() != null && option.configuration().inventory() != null) pools.add(option.configuration().inventory().poolId());
        }
        pools.forEach(poolId -> changes.record(environment, poolId, null));
    }

    private static Target target(SalesTarget target) {
        return switch (target) {
            case ProductTarget product -> new Target(product.productId(), null);
            case OptionTarget option -> new Target(option.productId(), option.optionId());
        };
    }

    private static <T> Result<T, Failure> failure(String message) {
        return Result.failure(new ProductCreationRejected(FailureKind.INVALID_INPUT, "target", message).failure());
    }

    /** Journal payload: the fingerprint changes with the target option or the reason, never with the actor. */
    private record Lifecycle(UUID optionId, String reason) {}
    private record Target(UUID productId, UUID optionId) {}
}
