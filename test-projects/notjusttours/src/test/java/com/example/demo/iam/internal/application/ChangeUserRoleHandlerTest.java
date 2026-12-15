package com.example.demo.iam.internal.application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import com.example.demo.iam.ChangeUserRoleUseCase.DemoteToCustomer;
import com.example.demo.iam.ChangeUserRoleUseCase.MakeUserAdmin;
import com.example.demo.iam.ChangeUserRoleUseCase.MakeUserSupplier;
import com.example.demo.iam.IamException;
import com.example.demo.iam.Role;
import com.example.demo.iam.internal.domain.user.Email;
import com.example.demo.iam.internal.domain.user.User;
import com.example.demo.iam.internal.domain.user.UserName;
import com.example.demo.iam.internal.domain.user.UserRepository;
import com.example.demo.shared.domain.Result;
import com.example.demo.supplier.SupplierQueries;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.ObjectProvider;

/**
 * Unit tests for {@link ChangeUserRoleHandler}: a mocked {@link UserRepository} + {@link SupplierQueries}
 * (behind a mocked {@link ObjectProvider}) over real {@link User} aggregates, so the "only a customer can
 * be promoted" rule and the supplier-eligibility gate are exercised for real.
 */
class ChangeUserRoleHandlerTest {

    private UserRepository users;
    private SupplierQueries suppliers;
    private ObjectProvider<SupplierQueries> supplierProvider;
    private ChangeUserRoleHandler handler;

    @BeforeEach
    @SuppressWarnings("unchecked")
    void setUp() {
        users = mock(UserRepository.class);
        suppliers = mock(SupplierQueries.class);
        supplierProvider = mock(ObjectProvider.class);
        when(supplierProvider.getIfAvailable()).thenReturn(suppliers);
        handler = new ChangeUserRoleHandler(users, supplierProvider);
    }

    @Test
    void makeUserSupplierPromotesACustomerWhenTheSupplierIsActive() {
        UUID supplierId = UUID.randomUUID();
        User user = customer();
        when(users.findById(user.id())).thenReturn(Optional.of(user));
        when(suppliers.isActiveSupplier(supplierId)).thenReturn(Optional.of(true));

        Result<Void, IamException> result = handler.execute(new MakeUserSupplier(user.id(), supplierId));

        assertThat(result.isSuccess()).isTrue();
        assertThat(user.role()).isEqualTo(Role.SUPPLIER);
        verify(users).save(user);
    }

    @Test
    void makeUserSupplierIsRejectedWhenTheSupplierIsNotActive() {
        UUID supplierId = UUID.randomUUID();
        User user = customer();
        when(users.findById(user.id())).thenReturn(Optional.of(user));
        when(suppliers.isActiveSupplier(supplierId)).thenReturn(Optional.of(false));

        Result<Void, IamException> result = handler.execute(new MakeUserSupplier(user.id(), supplierId));

        assertThat(errorOf(result)).isInstanceOf(IamException.SupplierNotEligible.class);
        assertThat(user.role()).isEqualTo(Role.CUSTOMER); // unchanged
        verify(users, never()).save(any());
    }

    @Test
    void makeUserSupplierIsRejectedWhenTheSupplierCannotBeConfirmed() {
        UUID supplierId = UUID.randomUUID();
        User user = customer();
        when(users.findById(user.id())).thenReturn(Optional.of(user));
        when(suppliers.isActiveSupplier(supplierId)).thenReturn(Optional.empty()); // unknown → fail closed

        Result<Void, IamException> result = handler.execute(new MakeUserSupplier(user.id(), supplierId));

        assertThat(errorOf(result)).isInstanceOf(IamException.SupplierNotEligible.class);
        verify(users, never()).save(any());
    }

    @Test
    void makeUserAdminPromotesACustomerWithoutConsultingTheSupplier() {
        User user = customer();
        when(users.findById(user.id())).thenReturn(Optional.of(user));

        Result<Void, IamException> result = handler.execute(new MakeUserAdmin(user.id()));

        assertThat(result.isSuccess()).isTrue();
        assertThat(user.role()).isEqualTo(Role.ADMIN);
        verify(users).save(user);
        verifyNoInteractions(suppliers);
    }

    /**
     * A stale admin screen promoting someone who is no longer a customer is an EXPECTED flow, so it answers as a
     * typed failure (a 422 at the edge), never as the aggregate's own IllegalStateException (a 500) — iam A6.
     */
    @Test
    void promotingANonCustomerFailsAsRoleChangeNotAllowed() {
        User user = customer();
        user.makeAdmin(); // no longer a CUSTOMER
        when(users.findById(user.id())).thenReturn(Optional.of(user));

        Result<Void, IamException> result = handler.execute(new MakeUserAdmin(user.id()));

        assertThat(errorOf(result)).isInstanceOfSatisfying(IamException.RoleChangeNotAllowed.class, e -> {
            assertThat(e.currentRole()).isEqualTo(Role.ADMIN);
            assertThat(e.requestedRole()).isEqualTo(Role.ADMIN);
        });
        assertThat(user.role()).isEqualTo(Role.ADMIN);
        verify(users, never()).save(any());
    }

    @Test
    void demoteToCustomerTakesAnAdminsRoleAway() {
        User user = customer();
        user.makeAdmin();
        when(users.findById(user.id())).thenReturn(Optional.of(user));

        Result<Void, IamException> result = handler.execute(new DemoteToCustomer(user.id()));

        assertThat(result.isSuccess()).isTrue();
        assertThat(user.role()).isEqualTo(Role.CUSTOMER);
        verify(users).save(user);
    }

    @Test
    void demotingANonAdminFailsAsRoleChangeNotAllowed() {
        User user = customer(); // a plain customer has nothing to be demoted from
        when(users.findById(user.id())).thenReturn(Optional.of(user));

        Result<Void, IamException> result = handler.execute(new DemoteToCustomer(user.id()));

        assertThat(errorOf(result)).isInstanceOf(IamException.RoleChangeNotAllowed.class);
        assertThat(user.role()).isEqualTo(Role.CUSTOMER);
        verify(users, never()).save(any());
    }

    @Test
    void rejectsAnUnknownUser() {
        UUID userId = UUID.randomUUID();
        when(users.findById(userId)).thenReturn(Optional.empty());

        Result<Void, IamException> result = handler.execute(new MakeUserSupplier(userId, UUID.randomUUID()));

        assertThat(errorOf(result)).isInstanceOf(IamException.UserNotFound.class);
        verify(users, never()).save(any());
    }

    private static User customer() {
        return User.registerWithEmail(new Email("ada@example.com"), new UserName("Ada", "Lovelace"), "hash");
    }

    private static IamException errorOf(Result<Void, IamException> result) {
        assertThat(result.isFailure()).isTrue();
        return ((Result.Failure<Void, IamException>) result).error();
    }
}