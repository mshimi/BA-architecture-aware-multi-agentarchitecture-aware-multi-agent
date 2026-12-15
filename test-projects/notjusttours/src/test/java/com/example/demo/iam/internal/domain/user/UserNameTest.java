package com.example.demo.iam.internal.domain.user;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import org.junit.jupiter.api.Test;

/**
 * Unit tests for the aggregate's {@link UserName} value object — it normalises and re-validates through
 * the boundary {@link com.example.demo.shared.inputs.UserName}, so a {@code User} can never hold a
 * blank or over-long name.
 */
class UserNameTest {

    @Test
    void trimsBothPartsAndComposesTheDisplayName() {
        UserName name = new UserName("  Ada  ", "  Lovelace  ");

        assertThat(name.firstName()).isEqualTo("Ada");
        assertThat(name.lastName()).isEqualTo("Lovelace");
        assertThat(name.displayName()).isEqualTo("Ada Lovelace");
    }

    @Test
    void treatsBlankLastNameAsAbsent() {
        UserName name = new UserName("Cher", "   ");

        assertThat(name.lastName()).isNull();
        assertThat(name.displayName()).isEqualTo("Cher");
    }

    @Test
    void rejectsBlankFirstName() {
        assertThatThrownBy(() -> new UserName("  ", "Doe")).isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void buildsFromTheBoundaryInputVo() {
        var input = com.example.demo.shared.inputs.UserName.of("Grace Hopper");

        UserName name = UserName.of(input);

        assertThat(name.firstName()).isEqualTo("Grace");
        assertThat(name.lastName()).isEqualTo("Hopper");
    }
}