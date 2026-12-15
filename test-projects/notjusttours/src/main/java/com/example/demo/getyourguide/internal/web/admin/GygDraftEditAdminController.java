package com.example.demo.getyourguide.internal.web.admin;

import com.example.demo.getyourguide.internal.application.usecases.*;
import com.example.demo.getyourguide.internal.application.usecases.UseCaseContract.*;
import com.example.demo.getyourguide.internal.domain.product.ProductContent;
import com.example.demo.getyourguide.internal.domain.shared.ChannelEnvironment;
import com.example.demo.shared.domain.Result;
import com.example.demo.shared.domain.i18n.Translated;
import com.example.demo.shared.web.ApiProblem;
import java.util.List;
import java.util.UUID;
import java.util.Optional;
import org.springframework.http.ResponseEntity;
import org.springframework.http.HttpStatusCode;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import org.springframework.web.bind.annotation.*;

/** Local draft edits only. Every action requires ADMIN, the expected owner version and an idempotency key. */
@RestController
@RequestMapping("/api/admin/getyourguide/environments/{environment}/products/{productId}")
public class GygDraftEditAdminController {
    private final EditProductContentUseCase content;
    private final AddDraftOptionUseCase add;
    private final EditDraftOptionContentUseCase wording;
    private final RemoveDraftOptionUseCase remove;
    private final SplitDraftPickupOptionUseCase split;

    public GygDraftEditAdminController(EditProductContentUseCase content, AddDraftOptionUseCase add,
            EditDraftOptionContentUseCase wording, RemoveDraftOptionUseCase remove, SplitDraftPickupOptionUseCase split) {
        this.content = content; this.add = add; this.wording = wording; this.remove = remove; this.split = split;
    }

    @PostMapping("/content")
    public ResponseEntity<?> content(@PathVariable ChannelEnvironment environment, @PathVariable UUID productId,
            @RequestHeader("Idempotency-Key") String key, @RequestBody ContentEdit request, JwtAuthenticationToken auth) {
        return response(content.execute(new EditProductContentUseCase.Command(context(environment, key, auth), productId,
                version(request.expectedVersion()), request.content())));
    }
    @PostMapping("/options")
    public ResponseEntity<?> add(@PathVariable ChannelEnvironment environment, @PathVariable UUID productId,
            @RequestHeader("Idempotency-Key") String key, @RequestBody OptionAdd request, JwtAuthenticationToken auth) {
        return response(add.execute(new AddDraftOptionUseCase.Command(context(environment, key, auth), productId,
                version(request.expectedVersion()), request.option())));
    }
    @PostMapping("/options/{optionId}/content")
    public ResponseEntity<?> wording(@PathVariable ChannelEnvironment environment, @PathVariable UUID productId, @PathVariable UUID optionId,
            @RequestHeader("Idempotency-Key") String key, @RequestBody WordingEdit request, JwtAuthenticationToken auth) {
        return response(wording.execute(new EditDraftOptionContentUseCase.Command(context(environment, key, auth), productId, optionId,
                version(request.expectedVersion()), request.title(), request.description())));
    }
    @PostMapping("/options/{optionId}/remove")
    public ResponseEntity<?> remove(@PathVariable ChannelEnvironment environment, @PathVariable UUID productId, @PathVariable UUID optionId,
            @RequestHeader("Idempotency-Key") String key, @RequestBody Versioned request, JwtAuthenticationToken auth) {
        return response(remove.execute(new RemoveDraftOptionUseCase.Command(context(environment, key, auth), productId, optionId,
                version(request.expectedVersion()))));
    }
    @PostMapping("/options/{optionId}/split")
    public ResponseEntity<?> split(@PathVariable ChannelEnvironment environment, @PathVariable UUID productId, @PathVariable UUID optionId,
            @RequestHeader("Idempotency-Key") String key, @RequestBody SplitEdit request, JwtAuthenticationToken auth) {
        return response(split.execute(new SplitDraftPickupOptionUseCase.Command(context(environment, key, auth), productId, optionId,
                version(request.expectedVersion()), request.titles())));
    }

    private static long version(Long value) { return value == null ? -1 : value; }
    static AdminContext context(ChannelEnvironment environment, String key, JwtAuthenticationToken auth) {
        if (auth == null || !auth.isAuthenticated() || auth.getAuthorities().stream().noneMatch(a -> a.getAuthority().equals("ROLE_ADMIN")))
            throw new AccessDeniedException("Administrator access is required");
        UUID actor;
        try { actor = UUID.fromString(auth.getToken().getSubject()); }
        catch (IllegalArgumentException | NullPointerException invalid) { throw new AccessDeniedException("Administrator identity is invalid"); }
        return new AdminContext(environment, actor, Optional.of(key));
    }
    static <T> ResponseEntity<?> response(Result<T, Failure> result) {
        return result.fold(product -> ResponseEntity.ok().body(product), failure -> {
            int status = switch (failure.kind()) {
                case NOT_FOUND -> 404;
                case FORBIDDEN -> 403;
                case VERSION_CONFLICT, IDEMPOTENCY_CONFLICT, INVALID_STATE -> 409;
                default -> 400;
            };
            var problem = ApiProblem.of(HttpStatusCode.valueOf(status), failure.kind().name(), failure.message());
            problem.setProperty("issues", failure.issues());
            return ApiProblem.response(problem);
        });
    }
    public record ContentEdit(Long expectedVersion, ProductContent content) {}
    public record OptionAdd(Long expectedVersion, ProductCreation.OptionInput option) {}
    public record WordingEdit(Long expectedVersion, Translated<String> title, Translated<String> description) {}
    public record Versioned(Long expectedVersion) {}
    public record SplitEdit(Long expectedVersion, List<SplitDraftPickupOptionUseCase.AreaTitle> titles) {}
}
