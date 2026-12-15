package com.example.demo.iam.internal.application;

import com.example.demo.iam.ChangeUserRoleUseCase;
import com.example.demo.iam.IamException;
import com.example.demo.iam.Role;
import com.example.demo.iam.internal.domain.user.User;
import com.example.demo.iam.internal.domain.user.UserRepository;
import com.example.demo.shared.annotations.UseCase;
import com.example.demo.shared.domain.Result;
import com.example.demo.supplier.SupplierQueries;
import java.util.Optional;
import java.util.UUID;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.transaction.annotation.Transactional;

/**
 * Implements {@link ChangeUserRoleUseCase}: loads the target user and applies the requested change on the
 * aggregate (which publishes {@code UserRoleChanged} on save). The role precondition — a promotion needs a
 * customer, a demotion an admin — is checked here first and answered as a typed
 * {@link IamException.RoleChangeNotAllowed} failure; the aggregate's own guard stays behind it as the last
 * line, so an illegal change can never slip through, but an expected one (a stale admin screen) is a 422,
 * not a 500.
 *
 * <p>A supplier promotion additionally validates the target supplier through the {@code supplier}
 * module's {@link SupplierQueries} port: it must exist and be active, otherwise the change is rejected.
 * The port is injected as an {@link ObjectProvider} so iam stays testable in isolation (it is absent in a
 * standalone iam module test, where the check simply fails closed).
 */
@UseCase
class ChangeUserRoleHandler implements ChangeUserRoleUseCase {

    private final UserRepository users;
    private final ObjectProvider<SupplierQueries> suppliers;

    ChangeUserRoleHandler(UserRepository users, ObjectProvider<SupplierQueries> suppliers) {
        this.users = users;
        this.suppliers = suppliers;
    }

    @Override
    @Transactional
    public Result<Void, IamException> execute(Command command) {
        Optional<User> found = users.findById(command.userId());
        if (found.isEmpty()) {
            return Result.failure(new IamException.UserNotFound(command.userId()));
        }
        User user = found.get();

        switch (command) {
            case MakeUserSupplier c -> {
                if (user.role() != Role.CUSTOMER) {
                    return Result.failure(
                            new IamException.RoleChangeNotAllowed(user.id(), user.role(), Role.SUPPLIER));
                }
                if (!isActiveSupplier(c.supplierId())) {
                    return Result.failure(new IamException.SupplierNotEligible(c.supplierId()));
                }
                user.makeSupplier(c.supplierId());
            }
            case MakeUserAdmin ignored -> {
                if (user.role() != Role.CUSTOMER) {
                    return Result.failure(
                            new IamException.RoleChangeNotAllowed(user.id(), user.role(), Role.ADMIN));
                }
                user.makeAdmin();
            }
            case DemoteToCustomer ignored -> {
                if (user.role() != Role.ADMIN) {
                    return Result.failure(
                            new IamException.RoleChangeNotAllowed(user.id(), user.role(), Role.CUSTOMER));
                }
                user.demoteToCustomer();
            }
        }

        users.save(user);
        return Result.success(null);
    }

    private boolean isActiveSupplier(UUID supplierId) {
        SupplierQueries queries = suppliers.getIfAvailable();
        // An empty answer ("no such supplier" / "cannot confirm") means fail closed.
        return queries != null && queries.isActiveSupplier(supplierId).orElse(false);
    }
}
