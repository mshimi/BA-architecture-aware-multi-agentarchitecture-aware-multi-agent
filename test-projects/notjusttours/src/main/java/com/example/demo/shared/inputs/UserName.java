package com.example.demo.shared.inputs;

/**
 * A person's name as a first / last pair. {@code firstName} is required; {@code lastName} is optional
 * (null for single-name accounts, e.g. some OAuth payloads). Both are trimmed on construction.
 *
 * <p>Build via {@link #of(String, String)} (from the parts) or {@link #of(String)} (split a single
 * display name on its first space).
 */
public record UserName(String firstName, String lastName) {

    /** Maximum length of each name part. */
    public static final int MAX_LENGTH = 100;

    public UserName {
        if (firstName == null || firstName.isBlank()) {
            throw new IllegalArgumentException("firstName must not be blank");
        }
        firstName = firstName.trim();
        lastName = (lastName == null || lastName.isBlank()) ? null : lastName.trim();
        if (firstName.length() > MAX_LENGTH) {
            throw new IllegalArgumentException("firstName must be at most " + MAX_LENGTH + " characters");
        }
        if (lastName != null && lastName.length() > MAX_LENGTH) {
            throw new IllegalArgumentException("lastName must be at most " + MAX_LENGTH + " characters");
        }
    }

    /** From explicit parts. {@code lastName} may be null/blank. */
    public static UserName of(String firstName, String lastName) {
        return new UserName(firstName, lastName);
    }

    /**
     * From a single display name, split on the first space — the first token is the first name, the
     * remainder is the last name (a heuristic; no last name when there is no space).
     */
    public static UserName of(String displayName) {
        if (displayName == null || displayName.isBlank()) {
            throw new IllegalArgumentException("displayName must not be blank");
        }
        String trimmed = displayName.trim();
        int space = trimmed.indexOf(' ');
        return space < 0
                ? new UserName(trimmed, null)
                : new UserName(trimmed.substring(0, space), trimmed.substring(space + 1));
    }

    /** {@code "First Last"}, or just the first name when there is no last name. */
    public String displayName() {
        return lastName == null ? firstName : firstName + " " + lastName;
    }
}