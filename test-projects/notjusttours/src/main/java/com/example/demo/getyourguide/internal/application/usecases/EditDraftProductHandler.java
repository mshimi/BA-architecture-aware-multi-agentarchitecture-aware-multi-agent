package com.example.demo.getyourguide.internal.application.usecases;

import com.example.demo.getyourguide.internal.application.ports.ProductCommandJournal;
import com.example.demo.getyourguide.internal.application.ports.ProductSourceGateway;
import com.example.demo.getyourguide.internal.application.usecases.UseCaseContract.*;
import com.example.demo.getyourguide.internal.domain.product.*;
import com.example.demo.getyourguide.internal.domain.shared.GygRepositoryConflictException;
import com.example.demo.shared.domain.Result;
import java.time.Clock;
import java.util.*;
import java.util.function.Function;
import org.springframework.stereotype.Service;

/** Draft editing orchestration. The journal transaction contains the version check, source reads, owner save and replay. */
@Service
public class EditDraftProductHandler implements EditProductContentUseCase, AddDraftOptionUseCase,
        EditDraftOptionContentUseCase, RemoveDraftOptionUseCase, SplitDraftPickupOptionUseCase {
    private final GygProductRepository products;
    private final ProductSourceGateway sources;
    private final ProductCommandJournal journal;
    private final Clock clock;

    public EditDraftProductHandler(GygProductRepository products, ProductSourceGateway sources, ProductCommandJournal journal, Clock clock) {
        this.products = products; this.sources = sources; this.journal = journal; this.clock = clock;
    }

    @Override public Result<ProductView, Failure> execute(EditProductContentUseCase.Command command) {
        return edit(command.context(), command.productId(), command.expectedVersion(), "EDIT_CONTENT", command.content(), product -> {
            if (command.content() == null) throw new IllegalArgumentException("Replacement content is required");
            // Existing media can be retained after catalog changes. New references must belong to a mapped source.
            var allowed = new HashSet<>(product.snapshot().content().mediaIds());
            var additions = command.content().mediaIds().stream().filter(id -> !allowed.contains(id)).toList();
            if (!additions.isEmpty()) {
                product.snapshot().options().stream().map(GygOption.State::mapping).filter(Objects::nonNull)
                        .map(ExcursionMapping::excursionId).distinct().forEach(id -> sources.find(id).ifPresent(source -> allowed.addAll(source.mediaIds())));
                if (!allowed.containsAll(additions)) throw new IllegalArgumentException("New media must belong to an excursion mapped to this product");
            }
            return product.editContent(command.content(), command.context().actorId(), clock.instant());
        });
    }

    @Override public Result<ProductView, Failure> execute(AddDraftOptionUseCase.Command command) {
        return edit(command.context(), command.productId(), command.expectedVersion(), "ADD_OPTION", command.option(), product -> {
            if (command.option() == null) throw new IllegalArgumentException("Option selection is required");
            var selection = new DraftOptionResolver(sources).resolve(List.of(command.option())).getFirst();
            product.addDraftOption(selection, command.context().actorId(), clock.instant());
            return true;
        });
    }

    @Override public Result<ProductView, Failure> execute(EditDraftOptionContentUseCase.Command command) {
        return edit(command.context(), command.productId(), command.expectedVersion(), "EDIT_OPTION_CONTENT",
                new Wording(command.optionId(), command.title(), command.description()), product ->
                    product.editOptionWording(command.optionId(), command.title(), command.description(), command.context().actorId(), clock.instant()));
    }

    @Override public Result<ProductView, Failure> execute(RemoveDraftOptionUseCase.Command command) {
        return edit(command.context(), command.productId(), command.expectedVersion(), "REMOVE_OPTION", command.optionId(), product -> {
            product.removeDraftOption(command.optionId(), command.context().actorId(), clock.instant());
            return true;
        });
    }

    @Override public Result<ProductView, Failure> execute(SplitDraftPickupOptionUseCase.Command command) {
        return edit(command.context(), command.productId(), command.expectedVersion(), "SPLIT_OPTION", new Split(command.optionId(), command.titles()), product -> {
            var original = product.snapshot().options().stream().filter(option -> option.id().equals(command.optionId())).findFirst()
                    .orElseThrow(() -> new NoSuchElementException("Option not found in this product"));
            if (original.mapping() == null || original.mapping().attendance() == null || original.mapping().attendance().pickupGroup() == null)
                throw new IllegalArgumentException("Select a grouped pickup option to split");
            if (command.titles().stream().anyMatch(title -> title.areaId() == null))
                throw new IllegalArgumentException("Each split title requires a pickup area");
            var inputs = command.titles().stream().map(title -> new ProductCreation.OptionInput(original.mapping().excursionId(),
                    title.areaId(), title.title(), original.description())).toList();
            product.splitDraftOption(command.optionId(), new DraftOptionResolver(sources).resolve(inputs), command.context().actorId(), clock.instant());
            return true;
        });
    }

    Result<ProductView, Failure> edit(AdminContext context, UUID productId, long expectedVersion,
            String operation, Object payload, Function<GygProduct, Boolean> action) {
        try {
            if (context == null || context.actorId() == null || context.environment() == null || productId == null)
                throw new IllegalArgumentException("Administrator, environment and product ID are required");
            if (context.commandKey() == null || context.commandKey().filter(key -> key.matches("[A-Za-z0-9._:-]{1,128}")).isEmpty())
                throw new IllegalArgumentException("A valid command key is required");
            if (expectedVersion < 0) throw new IllegalArgumentException("The saved product version is required");
            var saved = journal.execute(context, new EditPayload(operation, productId, expectedVersion, payload), () -> {
                var product = products.findByIdForUpdate(context.environment(), productId)
                        .orElseThrow(() -> new NoSuchElementException("Product not found in this environment"));
                if (product.version() != expectedVersion)
                    throw new ProductCreationRejected(FailureKind.VERSION_CONFLICT, "expectedVersion", "This product changed. Reload it before editing again.");
                if (product.snapshot().state() == ProductState.ARCHIVED)
                    throw new IllegalStateException("Archived products cannot be changed");
                return action.apply(product) ? products.save(product) : product;
            });
            return Result.success(CreateProductHandler.view(saved));
        } catch (ProductCreationRejected rejected) { return Result.failure(rejected.failure()); }
        catch (GygRepositoryConflictException conflict) { return failure(FailureKind.VERSION_CONFLICT, conflict.getMessage()); }
        catch (NoSuchElementException missing) { return failure(FailureKind.NOT_FOUND, missing.getMessage()); }
        catch (IllegalArgumentException invalid) { return failure(FailureKind.INVALID_INPUT, invalid.getMessage()); }
        catch (IllegalStateException invalid) { return failure(FailureKind.INVALID_STATE, invalid.getMessage()); }
    }

    private Result<ProductView, Failure> failure(FailureKind kind, String message) {
        return Result.failure(new ProductCreationRejected(kind, "product", message).failure());
    }
    private record EditPayload(String operation, UUID productId, long expectedVersion, Object input) {}
    private record Wording(UUID optionId, com.example.demo.shared.domain.i18n.Translated<String> title,
                           com.example.demo.shared.domain.i18n.Translated<String> description) {}
    private record Split(UUID optionId, List<SplitDraftPickupOptionUseCase.AreaTitle> titles) {}
}
