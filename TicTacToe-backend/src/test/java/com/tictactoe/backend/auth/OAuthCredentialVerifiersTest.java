package com.tictactoe.backend.auth;

import org.junit.jupiter.api.Test;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class OAuthCredentialVerifiersTest {

    @Test
    void get_returns_the_verifier_registered_for_the_provider() {
        // Arrange
        OAuthCredentialVerifier google = stubVerifier("google");
        OAuthCredentialVerifiers registry = new OAuthCredentialVerifiers(List.of(google));

        // Act
        OAuthCredentialVerifier resolved = registry.get("google");

        // Assert
        assertThat(resolved).isSameAs(google);
    }

    @Test
    void get_is_case_insensitive_because_the_path_segment_casing_is_untrusted() {
        // Arrange
        OAuthCredentialVerifier google = stubVerifier("google");
        OAuthCredentialVerifiers registry = new OAuthCredentialVerifiers(List.of(google));

        // Act + Assert
        assertThat(registry.get("GOOGLE")).isSameAs(google);
        assertThat(registry.get("Google")).isSameAs(google);
    }

    @Test
    void get_throws_UnknownOAuthProviderException_for_an_unregistered_provider() {
        // Arrange
        OAuthCredentialVerifiers registry =
                new OAuthCredentialVerifiers(List.of(stubVerifier("google")));

        // Act + Assert
        assertThatThrownBy(() -> registry.get("myspace"))
                .isInstanceOf(UnknownOAuthProviderException.class)
                .extracting("provider")
                .isEqualTo("myspace");
    }

    @Test
    void get_with_null_provider_id_throws_UnknownOAuthProviderException() {
        // Arrange
        OAuthCredentialVerifiers registry =
                new OAuthCredentialVerifiers(List.of(stubVerifier("google")));

        // Act + Assert
        assertThatThrownBy(() -> registry.get(null))
                .isInstanceOf(UnknownOAuthProviderException.class);
    }

    @Test
    void constructor_fails_fast_when_two_verifiers_declare_the_same_provider_id() {
        // Silently-shadowed adapters would be a nightmare to debug in prod. The
        // registry must refuse to start rather than pick one by iteration order.

        // Arrange
        OAuthCredentialVerifier a = stubVerifier("google");
        OAuthCredentialVerifier b = stubVerifier("google");

        // Act + Assert
        assertThatThrownBy(() -> new OAuthCredentialVerifiers(List.of(a, b)))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("Duplicate OAuthCredentialVerifier")
                .hasMessageContaining("google");
    }

    @Test
    void constructor_treats_provider_ids_case_insensitively_when_detecting_duplicates() {
        // Arrange
        OAuthCredentialVerifier upper = stubVerifier("GOOGLE");
        OAuthCredentialVerifier lower = stubVerifier("google");

        // Act + Assert
        assertThatThrownBy(() -> new OAuthCredentialVerifiers(List.of(upper, lower)))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("Duplicate");
    }

    private static OAuthCredentialVerifier stubVerifier(String providerId) {
        return new OAuthCredentialVerifier() {
            @Override public String providerId() { return providerId; }
            @Override public VerifiedIdentity verify(String credential) {
                throw new UnsupportedOperationException("not used in this test");
            }
        };
    }
}
