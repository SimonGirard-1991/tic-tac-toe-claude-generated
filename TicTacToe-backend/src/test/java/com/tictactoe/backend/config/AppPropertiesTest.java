package com.tictactoe.backend.config;

import org.junit.jupiter.api.Test;

import java.time.Duration;

import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * Guards the fail-fast on unresolved {@code ${VAR}} placeholders. Spring Boot
 * does not fail-fast on these by default — the ones that slip through surface
 * later as confusing verification errors (e.g. "audience mismatch" on every
 * Google login because the audience is literally "${GOOGLE_CLIENT_ID}").
 */
class AppPropertiesTest {

    @Test
    void construction_succeeds_when_all_values_are_concrete() {
        // Act + Assert
        assertThatCode(() -> new AppProperties(
                new AppProperties.OAuth(new AppProperties.Google("real-client-id")),
                new AppProperties.Session("secret", Duration.ofDays(7), "session"),
                "http://localhost:5173"
        )).doesNotThrowAnyException();
    }

    @Test
    void construction_fails_when_google_client_id_is_an_unresolved_placeholder() {
        // Act + Assert
        assertThatThrownBy(() -> new AppProperties.Google("${GOOGLE_CLIENT_ID}"))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("app.oauth.google.client-id")
                .hasMessageContaining("${GOOGLE_CLIENT_ID}");
    }

    @Test
    void construction_fails_when_session_secret_is_an_unresolved_placeholder() {
        // Act + Assert
        assertThatThrownBy(() -> new AppProperties.Session(
                "${SESSION_SECRET}", Duration.ofDays(7), "session"))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("app.session.secret");
    }

    @Test
    void construction_fails_when_frontend_origin_is_an_unresolved_placeholder() {
        // Act + Assert
        assertThatThrownBy(() -> new AppProperties(
                new AppProperties.OAuth(new AppProperties.Google("real-id")),
                new AppProperties.Session("real-secret", Duration.ofDays(7), "session"),
                "${FRONTEND_ORIGIN}"
        ))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("app.frontend-origin");
    }
}
