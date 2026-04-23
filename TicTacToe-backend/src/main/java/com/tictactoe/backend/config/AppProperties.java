package com.tictactoe.backend.config;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.validation.annotation.Validated;

import java.time.Duration;

/**
 * Typed bindings for everything under the {@code app.} prefix in
 * application.yml.
 *
 * <p>Kept as records — immutable, validated at startup, no Lombok.
 *
 * <p>OAuth configuration is namespaced under {@code app.oauth.<provider>.*}
 * so adding a new provider is purely additive: drop a new field on
 * {@link OAuth}, a matching sub-record, and a matching adapter — nothing
 * else in the app changes. Each provider sub-record is responsible for
 * validating its own fields, so {@link AppProperties} never branches on
 * provider.
 *
 * <p>Guards against a Spring Boot quirk: when a yml value is {@code ${FOO}}
 * and {@code FOO} is unset, Spring doesn't fail the bind — it silently passes
 * the literal {@code "${FOO}"} string through. That would surface later as
 * confusing verification errors (e.g. every Google login failing with
 * "invalid audience" because the audience is literally
 * {@code ${GOOGLE_CLIENT_ID}}). Each sub-record's compact constructor rejects
 * that pattern for its own fields via {@link #requireResolved}.
 */
@Validated
@ConfigurationProperties(prefix = "app")
public record AppProperties(
        @Valid OAuth oauth,
        @Valid Session session,
        @NotBlank String frontendOrigin
) {

    public AppProperties {
        requireResolved("app.frontend-origin", frontendOrigin);
    }

    /**
     * Package-private so nested records can call it. Each record validates
     * only its own fields — adding a provider never edits another record's
     * canonical constructor.
     */
    static void requireResolved(String name, String v) {
        if (v != null && v.startsWith("${") && v.endsWith("}")) {
            throw new IllegalStateException(
                    "Required env var not set for " + name + " (got literal placeholder "
                            + v + "). See application.yml.");
        }
    }

    /**
     * Container for per-provider OAuth config. A new provider is added by
     * appending a field here and a matching sub-record — no other part of
     * the app changes.
     */
    public record OAuth(@Valid Google google) {}

    public record Google(@NotBlank String clientId) {
        public Google {
            requireResolved("app.oauth.google.client-id", clientId);
        }
    }

    public record Session(
            @NotBlank String secret,
            @NotNull Duration ttl,
            @NotBlank String cookieName
    ) {
        public Session {
            requireResolved("app.session.secret", secret);
        }
    }
}
