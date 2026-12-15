package com.example.demo.admin.internal.web.inputs;

import com.example.demo.admin.AdminPermission;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import java.util.Set;

/**
 * Body for inviting a new administrator by email: the address the "set your password" mail goes to, the name the
 * account is created with, and the permissions to grant from the start (may be empty — grant later). An unknown
 * permission code fails to bind and answers 400.
 */
public record InviteAdminRequest(
        @NotBlank(message = "email is required") @Email(message = "email must be a valid address") String email,
        @NotBlank(message = "firstName is required") String firstName,
        String lastName,
        Set<AdminPermission> permissions) {
}
