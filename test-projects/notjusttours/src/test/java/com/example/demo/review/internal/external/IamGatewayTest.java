package com.example.demo.review.internal.external;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.example.demo.iam.UserDirectory;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.Test;

/**
 * The one shortening every public surface signs quotes with — "Marie L.", never a full surname. Pinned at
 * the gateway so the homepage testimonials and the excursion review cards cannot drift apart.
 */
class IamGatewayTest {

    private final UserDirectory users = mock(UserDirectory.class);
    private final IamGateway gateway = new IamGateway(users);

    private static final UUID USER = UUID.randomUUID();

    private void directoryAnswers(String displayName) {
        when(users.findContact(USER)).thenReturn(Optional.of(
                new UserDirectory.UserContact(USER, "u@example.com", displayName)));
    }

    @Test
    void aFullNameShortensToFirstNamePlusLastInitial() {
        directoryAnswers("Marie Laurent");
        assertThat(gateway.publicAuthorName(USER)).isEqualTo("Marie L.");
    }

    @Test
    void manyTokensKeepTheFirstNameAndTheLastInitial() {
        directoryAnswers("  Anna  Maria   van Dijk ");
        assertThat(gateway.publicAuthorName(USER)).isEqualTo("Anna D.");
    }

    @Test
    void aSingleTokenNameStandsAsItIs() {
        directoryAnswers("Cher");
        assertThat(gateway.publicAuthorName(USER)).isEqualTo("Cher");
    }

    @Test
    void aVanishedOrNamelessAccountIsNull() {
        when(users.findContact(USER)).thenReturn(Optional.empty());
        assertThat(gateway.publicAuthorName(USER)).isNull();

        when(users.findContact(USER)).thenReturn(Optional.of(
                new UserDirectory.UserContact(USER, "u@example.com", "   ")));
        assertThat(gateway.publicAuthorName(USER)).isNull();
    }
}
