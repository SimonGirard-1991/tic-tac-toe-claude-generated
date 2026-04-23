package com.tictactoe.backend.session;

import com.tictactoe.backend.config.AppProperties;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpHeaders;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Base64;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * Pure unit tests for JWT issuance + cookie construction. {@link Clock} is
 * always injected so expiry can be exercised deterministically.
 */
class SessionServiceTest {

    // 32 bytes → base64 encoded. HS256 requires at least 256 bits of key material.
    private static final String VALID_BASE64_SECRET =
            Base64.getEncoder().encodeToString(new byte[32]);

    private static final Instant T0 = Instant.parse("2026-01-15T10:00:00Z");
    private static final Duration TTL = Duration.ofHours(1);

    @Test
    void issue_then_parse_round_trips_the_user_id() {
        // Arrange
        SessionService service = serviceAt(T0);

        // Act
        String jwt = service.issue("user-42");

        // Assert
        assertThat(service.parse(jwt)).contains("user-42");
    }

    @Test
    void parse_returns_empty_when_the_token_has_expired() {
        // Arrange
        SessionService issuer = serviceAt(T0);
        String jwt = issuer.issue("user-42");
        // Advance the clock past TTL — the parser should reject the token.
        SessionService verifier = serviceAt(T0.plus(TTL).plusSeconds(1));

        // Act
        var parsed = verifier.parse(jwt);

        // Assert
        assertThat(parsed).isEmpty();
    }

    @Test
    void parse_returns_empty_for_garbage_input() {
        // Arrange
        SessionService service = serviceAt(T0);

        // Act + Assert
        assertThat(service.parse("not.a.jwt")).isEmpty();
        assertThat(service.parse("")).isEmpty();
        assertThat(service.parse("abc")).isEmpty();
    }

    @Test
    void parse_returns_empty_when_the_token_was_signed_with_a_different_secret() {
        // Arrange
        SessionService attacker = new SessionService(
                propsWithSecret(Base64.getEncoder().encodeToString(new byte[]{
                        9, 9, 9, 9, 9, 9, 9, 9, 9, 9, 9, 9, 9, 9, 9, 9,
                        9, 9, 9, 9, 9, 9, 9, 9, 9, 9, 9, 9, 9, 9, 9, 9
                })),
                fixedClock(T0));
        String forged = attacker.issue("intruder");
        SessionService service = serviceAt(T0);

        // Act
        var parsed = service.parse(forged);

        // Assert
        assertThat(parsed).isEmpty();
    }

    @Test
    void constructor_rejects_a_secret_that_is_not_valid_base64() {
        // Act + Assert
        assertThatThrownBy(() -> new SessionService(propsWithSecret("%%% not base64 %%%"), fixedClock(T0)))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("must be valid base64");
    }

    @Test
    void constructor_rejects_a_secret_that_decodes_to_fewer_than_32_bytes() {
        // Arrange
        String shortSecret = Base64.getEncoder().encodeToString(new byte[16]);

        // Act + Assert
        assertThatThrownBy(() -> new SessionService(propsWithSecret(shortSecret), fixedClock(T0)))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("openssl rand -base64 32");
    }

    @Test
    void buildSessionCookieHeader_sets_HttpOnly_SameSite_Lax_and_the_configured_name_and_TTL() {
        // Arrange
        SessionService service = serviceAt(T0);

        // Act
        HttpHeaders headers = service.buildSessionCookieHeader("some-jwt");

        // Assert
        List<String> setCookie = headers.get(HttpHeaders.SET_COOKIE);
        assertThat(setCookie).hasSize(1);
        String cookie = setCookie.get(0);
        assertThat(cookie).contains("session=some-jwt");
        assertThat(cookie).contains("HttpOnly");
        assertThat(cookie).contains("SameSite=Lax");
        assertThat(cookie).contains("Path=/");
        assertThat(cookie).contains("Max-Age=" + TTL.toSeconds());
    }

    @Test
    void buildExpiringCookieHeader_sets_Max_Age_0_to_clear_the_cookie_client_side() {
        // Arrange
        SessionService service = serviceAt(T0);

        // Act
        HttpHeaders headers = service.buildExpiringCookieHeader();

        // Assert
        String cookie = headers.getFirst(HttpHeaders.SET_COOKIE);
        assertThat(cookie).contains("session=");
        assertThat(cookie).contains("Max-Age=0");
    }

    @Test
    void cookieName_exposes_the_configured_cookie_name() {
        // Act + Assert
        assertThat(serviceAt(T0).cookieName()).isEqualTo("session");
    }

    // ---------- helpers ----------

    private static SessionService serviceAt(Instant now) {
        return new SessionService(propsWithSecret(VALID_BASE64_SECRET), fixedClock(now));
    }

    private static Clock fixedClock(Instant now) {
        return Clock.fixed(now, ZoneOffset.UTC);
    }

    private static AppProperties propsWithSecret(String secret) {
        return new AppProperties(
                new AppProperties.OAuth(new AppProperties.Google("test-client-id")),
                new AppProperties.Session(secret, TTL, "session"),
                "http://localhost:5173"
        );
    }
}
