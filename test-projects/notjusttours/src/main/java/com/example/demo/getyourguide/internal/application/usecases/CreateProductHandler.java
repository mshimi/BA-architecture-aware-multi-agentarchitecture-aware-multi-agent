package com.example.demo.getyourguide.internal.application.usecases;

import com.example.demo.getyourguide.internal.application.ports.ProductCreationJournal;
import com.example.demo.getyourguide.internal.application.ports.ProductSourceGateway;
import com.example.demo.getyourguide.internal.domain.product.*;
import com.example.demo.getyourguide.internal.application.usecases.ProductCreation.*;
import com.example.demo.getyourguide.internal.application.usecases.UseCaseContract.*;
import com.example.demo.shared.domain.Result;
import java.time.Clock;
import java.util.*;
import org.springframework.stereotype.Service;

/** Creation orchestration. The journal owns the transaction; sources are read and products saved within it. */
@Service
public class CreateProductHandler implements CreateDraftProductUseCase, CreateProductFromExcursionUseCase,
        CreateProductFromExcursionsUseCase {
    private final ProductSourceGateway sources;
    private final GygProductRepository products;
    private final ProductCreationJournal journal;
    private final Clock clock;

    public CreateProductHandler(ProductSourceGateway sources, GygProductRepository products,
            ProductCreationJournal journal, Clock clock) {
        this.sources = sources; this.products = products; this.journal = journal; this.clock = clock;
    }

    @Override
    public Result<ProductView, Failure> execute(CreateDraftProductUseCase.Command command) {
        var content = command.initialContent().orElseGet(ProductContent::empty);
        if (!content.mediaIds().isEmpty())
            return failed("content.mediaIds", "Empty creation does not attach media; select source media when creating from an excursion");
        return create(command.context(), new Draft(Mode.EMPTY, null, null,
                new ContentOverrides(content.title(), content.description()), List.of()), Mode.EMPTY);
    }

    @Override
    public Result<ProductView, Failure> execute(CreateProductFromExcursionUseCase.Command command) {
        return create(command.context(), command.draft(), Mode.FROM_EXCURSION);
    }

    @Override
    public Result<ProductView, Failure> execute(CreateProductFromExcursionsUseCase.Command command) {
        return create(command.context(), command.draft(), Mode.FROM_EXCURSIONS);
    }

    private Result<ProductView, Failure> create(AdminContext context, Draft draft, Mode expected) {
        try {
            require(context != null && context.actorId() != null && context.environment() != null,
                    "context", "Authenticated administrator and environment are required");
            require(context.commandKey() != null && context.commandKey().filter(k -> k.matches("[A-Za-z0-9._:-]{1,128}")).isPresent(),
                    "commandKey", "A command key of 1–128 letters, numbers, dots, colons, underscores or hyphens is required");
            require(draft != null && draft.mode() == expected, "mode", "Creation mode does not match this use case");
            return Result.success(view(journal.execute(context, draft, () -> createAndSave(context, draft))));
        } catch (ProductCreationRejected rejected) {
            return Result.failure(rejected.failure());
        } catch (IllegalArgumentException invalid) {
            return failed("product", invalid.getMessage());
        }
    }

    private GygProduct createAndSave(AdminContext context, Draft draft) {
        require(draft.options().size() <= 100, "options", "Select at most 100 options");
        require(draft.copy().mediaIds().size() <= 100, "copy.mediaIds", "Select at most 100 media items");
        var loaded = new HashMap<UUID, ProductSourceGateway.Source>();
        ProductSourceGateway.Source primary = null;
        if (draft.mode() == Mode.EMPTY) {
            require(draft.sourceExcursionId() == null && draft.options().isEmpty(), "options", "An empty product has no source options");
        } else {
            require(!draft.options().isEmpty(), "options", "Select at least one excursion/attendance combination");
            if (draft.mode() == Mode.FROM_EXCURSION) {
                primary = source(draft.sourceExcursionId(), loaded);
                require(draft.options().stream().allMatch(option -> primaryId(draft).equals(option.excursionId())),
                        "options", "Every option must reference the selected excursion");
            } else {
                require(draft.sourceExcursionId() == null, "sourceExcursionId", "Several-excursion creation has no single content source");
                require(draft.options().stream().map(OptionInput::excursionId).distinct().count() >= 2,
                        "options", "Select combinations from at least two excursions");
            }
        }
        if (primary == null)
            require(!draft.copy().title() && !draft.copy().description() && draft.copy().mediaIds().isEmpty(),
                    "copy", "Content copying is available only when creating from one excursion");
        else
            require(primary.mediaIds().containsAll(draft.copy().mediaIds()), "copy.mediaIds", "Selected media no longer belongs to the source excursion");

        var title = draft.content().title() != null ? draft.content().title()
                : primary != null && draft.copy().title() ? primary.title() : null;
        var description = draft.content().description() != null ? draft.content().description()
                : primary != null && draft.copy().description() ? primary.description() : null;
        var content = new ProductContent(title, description, draft.copy().mediaIds());
        var options = draft.options().isEmpty() ? List.<GygProduct.DraftOption>of() : new DraftOptionResolver(sources).resolve(draft.options());
        return products.save(GygProduct.createDraft(UUID.randomUUID(), context.environment(), content, options,
                context.actorId(), clock.instant()));
    }

    private UUID primaryId(Draft draft) { return draft.sourceExcursionId(); }

    private ProductSourceGateway.Source source(UUID id, Map<UUID, ProductSourceGateway.Source> loaded) {
        require(id != null, "excursionId", "A source excursion is required");
        return loaded.computeIfAbsent(id, key -> sources.find(key).orElseThrow(() ->
                new ProductCreationRejected(FailureKind.NOT_FOUND, "excursionId", "The source excursion no longer exists")));
    }

    private static void require(boolean condition, String field, String message) {
        if (!condition) throw new ProductCreationRejected(FailureKind.INVALID_INPUT, field, message);
    }

    private static Result<ProductView, Failure> failed(String field, String message) {
        return Result.failure(new ProductCreationRejected(FailureKind.INVALID_INPUT, field, message).failure());
    }

    static ProductView view(GygProduct product) {
        var s = product.snapshot();
        return new ProductView(s.id(), product.version(), s.environment(), s.content(), s.state(),
                Optional.ofNullable(s.remoteActivity()), s.options().stream().map(option ->
                new OptionView(option.id(), option.supplierProductId(), option.title(), option.description(),
                        option.state(), option.configurationRevision(), option.mapping(),
                        Optional.ofNullable(option.configuration()), Optional.ofNullable(option.remoteOption()),
                        option.remoteConnectionState())).toList());
    }
}

