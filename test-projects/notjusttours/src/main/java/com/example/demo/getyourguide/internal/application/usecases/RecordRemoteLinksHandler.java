package com.example.demo.getyourguide.internal.application.usecases;

import com.example.demo.getyourguide.internal.application.ports.ProductCommandJournal;
import com.example.demo.getyourguide.internal.application.usecases.UseCaseContract.*;
import com.example.demo.getyourguide.internal.domain.product.*;
import com.example.demo.getyourguide.internal.domain.shared.GygRepositoryConflictException;
import com.example.demo.shared.domain.Result;
import java.time.Clock;
import java.util.*;
import org.springframework.stereotype.Service;

/** All references, lookup keys and retry evidence commit in one GYG-owned transaction. */
@Service
public class RecordRemoteLinksHandler implements RecordRemoteLinksUseCase {
    private final GygProductRepository products;
    private final ProductCommandJournal journal;
    private final Clock clock;

    public RecordRemoteLinksHandler(GygProductRepository products, ProductCommandJournal journal, Clock clock) {
        this.products = products;
        this.journal = journal;
        this.clock = clock;
    }

    @Override public Result<Response, Failure> execute(Command command) {
        try {
            if (command == null || command.context() == null || command.context().actorId() == null
                    || command.context().environment() == null || command.productId() == null)
                throw new IllegalArgumentException("Administrator, environment and product ID are required");
            var context = command.context();
            if (context.commandKey() == null || context.commandKey().filter(k -> k.matches("[A-Za-z0-9._:-]{1,128}")).isEmpty())
                throw new IllegalArgumentException("A valid command key is required");
            if (command.expectedVersion() < 0) throw new IllegalArgumentException("The saved product version is required");
            if (command.remoteActivityId() == null || command.options() == null || command.options().size() > 100)
                throw new IllegalArgumentException("Provide an activity reference and/or up to 100 option references");
            if (command.remoteActivityId().filter(id -> id <= 0).isPresent()
                    || command.options().stream().anyMatch(o -> o == null || o.optionId() == null || o.remoteOptionId() <= 0))
                throw new IllegalArgumentException("GetYourGuide IDs must be positive and each option needs its local ID");
            if (command.remoteActivityId().isEmpty() && command.options().isEmpty())
                throw new IllegalArgumentException("At least one GetYourGuide reference is required");
            var options = command.options().stream().sorted(Comparator.comparing(OptionLinkInput::optionId)).toList();
            if (options.stream().map(OptionLinkInput::optionId).distinct().count() != options.size()
                    || options.stream().map(OptionLinkInput::remoteOptionId).distinct().count() != options.size())
                throw new IllegalArgumentException("Each local and GetYourGuide option ID must occur only once");
            var saved = journal.execute(context, new Payload("RECORD_REMOTE_LINKS", command.productId(),
                    command.expectedVersion(), command.remoteActivityId(), options), () -> {
                var product = products.findByIdForUpdate(context.environment(), command.productId())
                        .orElseThrow(() -> new NoSuchElementException("Product not found in this environment"));
                if (product.version() != command.expectedVersion())
                    throw new ProductCreationRejected(FailureKind.VERSION_CONFLICT, "expectedVersion", "This product changed. Reload it before saving references.");
                if (product.snapshot().state() == ProductState.ARCHIVED)
                    throw new IllegalStateException("Archived products cannot be linked");
                boolean changed = false;
                var now = clock.instant();
                if (command.remoteActivityId().isPresent())
                    changed = product.recordRemoteActivity(command.remoteActivityId().get(), context.actorId(), now);
                for (var option : options)
                    changed |= product.recordRemoteOption(option.optionId(), option.remoteOptionId(), context.actorId(), now);
                return changed ? products.save(product) : product;
            });
            var evidence = new ArrayList<LinkVerification>();
            String detail = "Administrator-supplied reference; remote ownership and connectivity have not been verified.";
            if (command.remoteActivityId().isPresent()) evidence.add(new LinkVerification(Optional.empty(), false, detail));
            options.forEach(o -> evidence.add(new LinkVerification(Optional.of(o.optionId()), false, detail)));
            return Result.success(new Response(CreateProductHandler.view(saved), List.copyOf(evidence)));
        } catch (ProductCreationRejected rejected) { return Result.failure(rejected.failure()); }
        catch (GygRepositoryConflictException duplicate) {
            return failure(FailureKind.REFERENCE_MISMATCH, "A GetYourGuide activity or option ID is already assigned in this environment.");
        }
        catch (NoSuchElementException missing) { return failure(FailureKind.NOT_FOUND, missing.getMessage()); }
        catch (IllegalArgumentException invalid) { return failure(FailureKind.INVALID_INPUT, invalid.getMessage()); }
        catch (IllegalStateException invalid) { return failure(FailureKind.INVALID_STATE, invalid.getMessage()); }
    }

    private Result<Response, Failure> failure(FailureKind kind, String message) {
        return Result.failure(new ProductCreationRejected(kind, "remoteLinks", message).failure());
    }
    private record Payload(String operation, UUID productId, long expectedVersion,
                           Optional<Long> remoteActivityId, List<OptionLinkInput> options) {}
}
