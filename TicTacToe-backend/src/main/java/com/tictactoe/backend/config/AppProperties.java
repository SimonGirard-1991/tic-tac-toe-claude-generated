package com.tictactoe.backend.config;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.validation.annotation.Validated;

import java.time.Duration;

/**
 * Typed bindings for everything under the {@code app.} prefix in application.yml.
 *
 * <p>Kept as records — immutable, validated at startup, no Lombok.
 *
 * <p>Guards against a Spring Boot quirk: when a yml value is {@code ${FOO}}
 * and {@code FOO} is unset, Spring doesn't fail the bind — it silently passes
 * the literal {@code "${FOO}"} string through. That would surface later as
 * confusing verification errors (e.g. every Google login failing with "invalid
 * audience" because the audience is literally {@code ${GOOGLE_CLIENT_ID}}).
 * The canonical constructor rejects that pattern uniformly across all fields.
 */
@Validated
@ConfigurationProperties(prefix = "app")
public record AppProperties(
        @Valid Google google,
        @Valid Session session,
        @NotBlank String frontendOrigin
) {

    public AppProperties {
        requireResolved("app.google.client-id", google.clientId());
        requireResolved("app.session.secret",   session.secret());
        requireResolved("app.frontend-origin",  frontendOrigin);
    }

    private static void requireResolved(String name, String v) {
        if (v != null && v.startsWith("${") && v.endsWith("}")) {
            throw new IllegalStateException(
                    "Required env var not set for " + name + " (got literal placeholder "
                            + v + "). See application.yml.");
        }
    }

    public record Google(@NotBlank String clientId) {}

    public record Session(
            @NotBlank String secret,
            @NotNull Duration ttl,
            @NotBlank String cookieName
    ) {}
}
