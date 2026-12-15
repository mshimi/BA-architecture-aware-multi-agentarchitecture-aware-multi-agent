package com.example.demo.shared.web;

import java.util.UUID;

/**
 * The signed-in customer making the current request — id, display name, email.
 *
 * <p>Deliberately the same shape as {@code security.UserRole.CustomerRole}, because it is the same thing read
 * from the same token claims. It exists separately so a module that {@code security} itself reads — the
 * {@code customer} module does, for the session response's locale block — can still identify its own caller
 * without importing {@code security} and closing a module cycle.
 *
 * <p>Living in {@code shared} is what makes that work: every module may depend on {@code shared}, and
 * {@code shared} depends on nothing, so no edge it creates can ever cycle.
 */
public record CustomerPrincipal(UUID id, String name, String email) {
}
