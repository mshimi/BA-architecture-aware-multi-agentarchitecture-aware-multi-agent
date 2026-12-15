package com.example.demo.admin.internal.domain.admin;

import com.example.demo.iam.Role;
import java.util.UUID;

/**
 * The typed failures of managing administrators — thrown by the use cases (so a {@code @Transactional} body rolls
 * back the iam half too), mapped to HTTP by the module's web advice. Same shape as {@code IamException}: a sealed
 * interface whose variants are {@code final RuntimeException}s, so the advice can switch exhaustively.
 */
public sealed interface AdminException {

    /** No admin record exists for this id (never provisioned). */
    final class AdminNotFound extends RuntimeException implements AdminException {
        public AdminNotFound(UUID adminId) {
            super("No administrator with id " + adminId);
        }
    }

    /** The admin's access was already revoked — re-instate (promote again) rather than edit. */
    final class AdminRevoked extends RuntimeException implements AdminException {
        public AdminRevoked(UUID adminId) {
            super("Administrator " + adminId + " is revoked");
        }
    }

    /** The account is already an active administrator. */
    final class AlreadyAdmin extends RuntimeException implements AdminException {
        public AlreadyAdmin(UUID userId) {
            super("User " + userId + " is already an administrator");
        }
    }

    /** Only a plain customer can be promoted; this account holds another role. */
    final class NotACustomer extends RuntimeException implements AdminException {
        private final Role currentRole;

        public NotACustomer(UUID userId, Role currentRole) {
            super("User " + userId + " cannot be promoted — current role: " + currentRole);
            this.currentRole = currentRole;
        }

        public Role currentRole() {
            return currentRole;
        }
    }

    /** No account exists for the id a promotion named. */
    final class UserNotFound extends RuntimeException implements AdminException {
        public UserNotFound(UUID userId) {
            super("No user with id " + userId);
        }
    }

    /** The invited address already has an account — promote that account instead of inviting it. */
    final class EmailAlreadyRegistered extends RuntimeException implements AdminException {
        public EmailAlreadyRegistered(String email) {
            super("An account already exists for " + email + " — promote it instead of inviting it");
        }
    }

    /** An admin tried to revoke their own access — someone else has to do that. */
    final class CannotRevokeSelf extends RuntimeException implements AdminException {
        public CannotRevokeSelf() {
            super("An administrator cannot revoke their own access");
        }
    }

    /**
     * The change would leave nobody able to manage administrators: this is the last active holder of
     * {@code MANAGE_ADMINS}, so it can neither be revoked nor stripped of that permission.
     */
    final class LastManagingAdmin extends RuntimeException implements AdminException {
        public LastManagingAdmin(UUID adminId) {
            super("Administrator " + adminId + " is the last one who can manage administrators");
        }
    }
}
