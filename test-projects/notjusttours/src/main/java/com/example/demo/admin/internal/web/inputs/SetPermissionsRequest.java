package com.example.demo.admin.internal.web.inputs;

import com.example.demo.admin.AdminPermission;
import jakarta.validation.constraints.NotNull;
import java.util.Set;

/** Body for replacing an administrator's whole permission set. Empty clears everything (subject to the lockout rule). */
public record SetPermissionsRequest(@NotNull(message = "permissions is required") Set<AdminPermission> permissions) {
}
