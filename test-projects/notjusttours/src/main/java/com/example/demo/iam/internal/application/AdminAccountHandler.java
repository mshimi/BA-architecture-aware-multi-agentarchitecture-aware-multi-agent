package com.example.demo.iam.internal.application;

import com.example.demo.iam.AdminAccountUseCase;
import com.example.demo.iam.IamException;
import com.example.demo.iam.PasswordManagerUseCase;
import com.example.demo.iam.internal.domain.user.Email;
import com.example.demo.iam.internal.domain.user.User;
import com.example.demo.iam.internal.domain.user.UserName;
import com.example.demo.iam.internal.domain.user.UserRepository;
import com.example.demo.shared.annotations.UseCase;
import com.example.demo.shared.domain.Result;
import java.util.UUID;
import org.springframework.transaction.annotation.Transactional;

/**
 * Implements {@link AdminAccountUseCase}: the invited account is created with no usable password and a
 * password reset is requested for it in the same transaction, so the invitee's "set your password" mail rides
 * the reset flow that already exists — token issued here, mail sent by the {@code email} module after commit on
 * {@code UserPasswordResetRequested}. Nothing about the invitation is committed unless both halves succeed.
 */
@UseCase
class AdminAccountHandler implements AdminAccountUseCase {

    private final UserRepository users;
    private final PasswordManagerUseCase passwords;

    AdminAccountHandler(UserRepository users, PasswordManagerUseCase passwords) {
        this.users = users;
        this.passwords = passwords;
    }

    @Override
    @Transactional
    public Result<UUID, IamException> execute(Command command) {
        return switch (command) {
            case Invite invite -> invite(invite);
        };
    }

    private Result<UUID, IamException> invite(Invite command) {
        Email email = Email.of(command.email());
        if (users.existsByEmail(email.value())) {
            return Result.failure(new IamException.EmailAlreadyRegistered(command.email()));
        }
        User user = users.save(User.inviteAdmin(email, UserName.of(command.name())));
        // The reset request looks the user up by email, so the row must be visible: save() flushes on the
        // repository call, and both run inside this transaction.
        Result<Void, IamException> reset = passwords.execute(new PasswordManagerUseCase.Request(command.email()));
        if (reset instanceof Result.Failure<Void, IamException> failure) {
            return Result.failure(failure.error());
        }
        return Result.success(user.id());
    }
}
