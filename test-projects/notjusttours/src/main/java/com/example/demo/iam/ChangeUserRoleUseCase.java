package com.example.demo.iam;

import com.example.demo.shared.domain.Result;
import java.util.Objects;
import java.util.UUID;

/**
 * Use case: change a user's {@link Role} — an administrative action. The two promotions a customer can
 * receive — become a supplier or an admin — and the one demotion an admin can: back to a customer. A
 * promotion needs a current {@link Role#CUSTOMER}, a demotion a current {@link Role#ADMIN}; anything else
 * fails as {@link IamException.RoleChangeNotAllowed} rather than throwing.
 */
public interface ChangeUserRoleUseCase {

    Result<Void, IamException> execute(Command command);

    /** A role-change request. Sealed so the handler can exhaustively {@code switch}. */
    sealed interface Command {

        /** The account whose role changes. */
        UUID userId();
    }

    /** Promote a customer to {@link Role#SUPPLIER}, linking them to the given supplier. */
    record MakeUserSupplier(UUID userId, UUID supplierId) implements Command {
        public MakeUserSupplier {
            Objects.requireNonNull(userId, "userId");
            Objects.requireNonNull(supplierId, "supplierId");
        }
    }

    /** Promote a customer to {@link Role#ADMIN}. */
    record MakeUserAdmin(UUID userId) implements Command {
        public MakeUserAdmin {
            Objects.requireNonNull(userId, "userId");
        }
    }

    /** Take an admin's role away — back to a plain {@link Role#CUSTOMER}; the account keeps working. */
    record DemoteToCustomer(UUID userId) implements Command {
        public DemoteToCustomer {
            Objects.requireNonNull(userId, "userId");
        }
    }
}
