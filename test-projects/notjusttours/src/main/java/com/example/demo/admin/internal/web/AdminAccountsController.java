package com.example.demo.admin.internal.web;

import com.example.demo.admin.internal.application.InviteAdminUseCase;
import com.example.demo.admin.internal.application.PromoteCustomerToAdminUseCase;
import com.example.demo.admin.internal.application.RevokeAdminUseCase;
import com.example.demo.admin.internal.application.SetAdminPermissionsUseCase;
import com.example.demo.admin.internal.domain.admin.AdminException;
import com.example.demo.admin.internal.domain.admin.AdminStatus;
import com.example.demo.admin.internal.queries.AdminAccountQueries;
import com.example.demo.admin.internal.queries.AdminSearch;
import com.example.demo.admin.internal.web.inputs.InviteAdminRequest;
import com.example.demo.admin.internal.web.inputs.PromoteCustomerRequest;
import com.example.demo.admin.internal.web.inputs.SetPermissionsRequest;
import com.example.demo.admin.internal.web.views.AdminView;
import com.example.demo.security.CurrentAdmin;
import com.example.demo.security.UserRole;
import com.example.demo.shared.Page;
import com.example.demo.shared.inputs.Email;
import com.example.demo.shared.inputs.UserName;
import jakarta.validation.Valid;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * Admin API for managing the administrators themselves ({@code /api/admin/admins}; ROLE_ADMIN <em>and</em>
 * {@code PERM_MANAGE_ADMINS} — the security path rule demands the permission, so a plain admin never reaches this
 * class). List / detail / the permission catalogue; invite a new admin, promote an existing customer, replace an
 * admin's permissions, revoke. The caller's own id comes from the token, never from the body — it is who did it,
 * and it is what stops them revoking themselves. Domain failures are mapped by {@link AdminExceptionAdvice}.
 */
@RestController
@RequestMapping("/api/admin/admins")
class AdminAccountsController {

    private final AdminAccountQueries queries;
    private final AdminViewMapper mapper;
    private final InviteAdminUseCase invite;
    private final PromoteCustomerToAdminUseCase promote;
    private final SetAdminPermissionsUseCase setPermissions;
    private final RevokeAdminUseCase revoke;

    AdminAccountsController(AdminAccountQueries queries, AdminViewMapper mapper, InviteAdminUseCase invite,
            PromoteCustomerToAdminUseCase promote, SetAdminPermissionsUseCase setPermissions,
            RevokeAdminUseCase revoke) {
        this.queries = queries;
        this.mapper = mapper;
        this.invite = invite;
        this.promote = promote;
        this.setPermissions = setPermissions;
        this.revoke = revoke;
    }

    /** The searchable list — text over email / name, optional status, sort, paging. */
    @GetMapping
    Page<AdminView.AdminSummary> list(
            @RequestParam(required = false) String query,
            @RequestParam(required = false) AdminStatus status,
            @RequestParam(required = false) AdminSearch.Sort sort,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {
        return mapper.toPage(queries.search(new AdminSearch(query, status, sort, page, size)));
    }

    /** Every permission that exists, with its wording — what the console offers to grant. */
    @GetMapping("/permissions")
    List<AdminView.PermissionView> permissions() {
        return mapper.catalogue();
    }

    @GetMapping("/{id}")
    AdminView.AdminDetailsView get(@PathVariable UUID id, @CurrentAdmin UserRole.AdminRole caller) {
        return queries.byId(id)
                .map(row -> mapper.details(row, caller.id()))
                .orElseThrow(() -> new AdminException.AdminNotFound(id));
    }

    /** Invite a colleague by email; they set their password from the mail. {@code 201} with the new admin's id. */
    @PostMapping
    ResponseEntity<AdminView.Created> invite(@Valid @RequestBody InviteAdminRequest request,
            @CurrentAdmin UserRole.AdminRole caller) {
        UUID id = invite.execute(caller.id(), new Email(request.email()),
                new UserName(request.firstName(), request.lastName()), orEmpty(request.permissions()));
        return ResponseEntity.status(HttpStatus.CREATED).body(new AdminView.Created(id));
    }

    /** Make an existing customer an administrator. {@code 201} with the admin's id (= the user's id). */
    @PostMapping("/promote")
    ResponseEntity<AdminView.Created> promote(@Valid @RequestBody PromoteCustomerRequest request,
            @CurrentAdmin UserRole.AdminRole caller) {
        UUID id = promote.execute(caller.id(), request.customerId(), orEmpty(request.permissions()));
        return ResponseEntity.status(HttpStatus.CREATED).body(new AdminView.Created(id));
    }

    /** Replace what an administrator may do; ends their sessions so the next sign-in carries the new set. */
    @PutMapping("/{id}/permissions")
    ResponseEntity<Void> setPermissions(@PathVariable UUID id, @Valid @RequestBody SetPermissionsRequest request,
            @CurrentAdmin UserRole.AdminRole caller) {
        setPermissions.execute(caller.id(), id, orEmpty(request.permissions()));
        return ResponseEntity.noContent().build();
    }

    /** Take an administrator's access away — the account lives on as a customer. */
    @DeleteMapping("/{id}")
    ResponseEntity<Void> revoke(@PathVariable UUID id, @CurrentAdmin UserRole.AdminRole caller) {
        revoke.execute(caller.id(), id);
        return ResponseEntity.noContent().build();
    }

    private static <T> Set<T> orEmpty(Set<T> values) {
        return values == null ? Set.of() : values;
    }
}
