package com.tictactoe.backend.session;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.server.ResponseStatusException;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class AuthenticatedUserTest {

    @BeforeEach
    @AfterEach
    void clearSecurityContext() {
        SecurityContextHolder.clearContext();
    }

    @Test
    void current_returns_the_AuthenticatedUser_stored_on_the_security_context() {
        // Arrange
        AuthenticatedUser principal = new AuthenticatedUser("u-1");
        SecurityContextHolder.getContext().setAuthentication(
                new UsernamePasswordAuthenticationToken(principal, "n/a", List.of()));

        // Act
        AuthenticatedUser current = AuthenticatedUser.current();

        // Assert
        assertThat(current).isSameAs(principal);
    }

    @Test
    void current_throws_401_ResponseStatusException_when_no_authentication_is_set() {
        // Act + Assert
        assertThatThrownBy(AuthenticatedUser::current)
                .isInstanceOf(ResponseStatusException.class)
                .extracting(e -> ((ResponseStatusException) e).getStatusCode())
                .isEqualTo(HttpStatus.UNAUTHORIZED);
    }

    @Test
    void current_throws_401_when_the_principal_is_not_an_AuthenticatedUser() {
        // Defensive: if some other filter ever plants a different principal
        // shape, the rest of the app must not silently accept it.

        // Arrange
        SecurityContextHolder.getContext().setAuthentication(
                new UsernamePasswordAuthenticationToken("plain-string-principal", "n/a", List.of()));

        // Act + Assert
        assertThatThrownBy(AuthenticatedUser::current)
                .isInstanceOf(ResponseStatusException.class)
                .extracting(e -> ((ResponseStatusException) e).getStatusCode())
                .isEqualTo(HttpStatus.UNAUTHORIZED);
    }
}
