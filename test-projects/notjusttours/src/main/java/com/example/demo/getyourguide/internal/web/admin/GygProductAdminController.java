package com.example.demo.getyourguide.internal.web.admin;

import com.example.demo.getyourguide.internal.application.usecases.*;
import com.example.demo.getyourguide.internal.application.usecases.ProductCreation.*;
import com.example.demo.getyourguide.internal.application.usecases.UseCaseContract.*;
import com.example.demo.getyourguide.internal.domain.product.ProductContent;
import com.example.demo.getyourguide.internal.domain.shared.ChannelEnvironment;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.http.ResponseEntity;
import org.springframework.http.HttpStatusCode;
import com.example.demo.shared.web.ApiProblem;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import org.springframework.web.bind.annotation.*;

/** Local admin creation only. The API security chain and this adapter both require an authenticated admin. */
@RestController
@RequestMapping("/api/admin/getyourguide/environments/{environment}/products")
public class GygProductAdminController {
    private final CreateDraftProductUseCase empty;
    private final CreateProductFromExcursionUseCase single;
    private final CreateProductFromExcursionsUseCase multiple;

    public GygProductAdminController(CreateDraftProductUseCase empty, CreateProductFromExcursionUseCase single,
            CreateProductFromExcursionsUseCase multiple) {
        this.empty = empty; this.single = single; this.multiple = multiple;
    }

    @PostMapping
    public ResponseEntity<?> create(@PathVariable ChannelEnvironment environment,
            @RequestHeader("Idempotency-Key") String commandKey, @RequestBody Draft request,
            JwtAuthenticationToken authentication) {
        if (authentication == null || !authentication.isAuthenticated() || authentication.getAuthorities().stream()
                .noneMatch(authority -> authority.getAuthority().equals("ROLE_ADMIN")))
            throw new AccessDeniedException("Administrator access is required");
        UUID actor;
        try { actor = UUID.fromString(authentication.getToken().getSubject()); }
        catch (IllegalArgumentException | NullPointerException ex) { throw new AccessDeniedException("Administrator identity is invalid"); }
        var context = new AdminContext(environment, actor, Optional.of(commandKey));
        if (request.mode() == null) return invalid("mode", "Select a creation mode");
        if (request.mode() == Mode.EMPTY && (request.sourceExcursionId() != null || !request.options().isEmpty()
                || request.copy().title() || request.copy().description() || !request.copy().mediaIds().isEmpty()))
            return invalid("mode", "Empty creation cannot contain source options or copy selections");
        try {
            var result = switch (request.mode()) {
                case EMPTY -> empty.execute(new CreateDraftProductUseCase.Command(context,
                        Optional.of(new ProductContent(request.content().title(), request.content().description(), List.of()))));
                case FROM_EXCURSION -> single.execute(new CreateProductFromExcursionUseCase.Command(context, request));
                case FROM_EXCURSIONS -> multiple.execute(new CreateProductFromExcursionsUseCase.Command(context, request));
            };
            return result.fold(product -> ResponseEntity.status(201).body(product), GygProductAdminController::failure);
        } catch (IllegalArgumentException ex) {
            return invalid("content", ex.getMessage());
        }
    }

    private static ResponseEntity<?> invalid(String field, String message) {
        return failure(new ProductCreationRejected(FailureKind.INVALID_INPUT, field, message).failure());
    }

    private static ResponseEntity<?> failure(Failure failure) {
        int status = switch (failure.kind()) {
            case NOT_FOUND -> 404;
            case FORBIDDEN -> 403;
            case IDEMPOTENCY_CONFLICT, VERSION_CONFLICT -> 409;
            default -> 400;
        };
        var problem = ApiProblem.of(HttpStatusCode.valueOf(status), failure.kind().name(), failure.message());
        problem.setProperty("issues", failure.issues());
        return ApiProblem.response(problem);
    }
}
