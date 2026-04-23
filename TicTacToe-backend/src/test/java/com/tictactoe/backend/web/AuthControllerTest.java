package com.tictactoe.backend.web;

import com.tictactoe.backend.auth.InvalidOAuthCredentialException;
import com.tictactoe.backend.auth.LoginWithOAuthProviderUseCase;
import com.tictactoe.backend.auth.OAuthVerifierUnavailableException;
import com.tictactoe.backend.auth.UnknownOAuthProviderException;
import com.tictactoe.backend.score.Score;
import com.tictactoe.backend.session.SessionService;
import com.tictactoe.backend.user.User;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Slice tests for {@link AuthController}. Covers every documented status code
 * (200, 400, 401, 502) for {@code POST /auth/oauth/{provider}}, plus the bean
 * validation on the request body and the cookie construction on success.
 *
 * <p>{@code addFilters = false} takes the real security chain out of the
 * picture — this test is about HTTP↔use-case translation, not the auth stack.
 * Security behaviour at the edge belongs in an integration test.
 */
@WebMvcTest(AuthController.class)
@AutoConfigureMockMvc(addFilters = false)
class AuthControllerTest {

    @Autowired private MockMvc mockMvc;

    @MockitoBean private LoginWithOAuthProviderUseCase loginUseCase;
    @MockitoBean private SessionService sessionService;

    @Test
    void POST_auth_oauth_google_returns_200_with_user_and_score_and_sets_session_cookie() throws Exception {
        // Arrange
        User user = new User("u-1", "google", "sub-1",
                "alice@example.com", "Alice", null);
        LoginWithOAuthProviderUseCase.Result result =
                new LoginWithOAuthProviderUseCase.Result(user, new Score(3, 1, 0), "jwt-xyz");
        when(loginUseCase.execute(eq("google"), anyString())).thenReturn(result);
        HttpHeaders cookieHeaders = new HttpHeaders();
        cookieHeaders.add(HttpHeaders.SET_COOKIE,
                "session=jwt-xyz; Path=/; Max-Age=604800; HttpOnly; SameSite=Lax");
        when(sessionService.buildSessionCookieHeader("jwt-xyz")).thenReturn(cookieHeaders);

        // Act + Assert
        mockMvc.perform(post("/auth/oauth/google")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"credential": "id-token"}"""))
                .andExpect(status().isOk())
                .andExpect(header().string(HttpHeaders.SET_COOKIE,
                        org.hamcrest.Matchers.containsString("session=jwt-xyz")))
                .andExpect(jsonPath("$.user.id").value("u-1"))
                .andExpect(jsonPath("$.user.email").value("alice@example.com"))
                .andExpect(jsonPath("$.score.wins").value(3))
                .andExpect(jsonPath("$.score.losses").value(1))
                .andExpect(jsonPath("$.score.draws").value(0));
    }

    @Test
    void POST_auth_oauth_returns_400_for_an_unknown_provider() throws Exception {
        // Arrange
        when(loginUseCase.execute(eq("myspace"), anyString()))
                .thenThrow(new UnknownOAuthProviderException("myspace"));

        // Act + Assert
        mockMvc.perform(post("/auth/oauth/myspace")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"credential": "x"}"""))
                .andExpect(status().isBadRequest())
                .andExpect(content().contentType(MediaType.APPLICATION_JSON))
                .andExpect(jsonPath("$.code").value("UNKNOWN_PROVIDER"))
                .andExpect(jsonPath("$.message").value(org.hamcrest.Matchers.containsString("myspace")));
    }

    @Test
    void POST_auth_oauth_returns_401_when_the_credential_is_rejected_by_the_provider() throws Exception {
        // Arrange
        when(loginUseCase.execute(eq("google"), anyString()))
                .thenThrow(new InvalidOAuthCredentialException("google"));

        // Act + Assert
        mockMvc.perform(post("/auth/oauth/google")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"credential": "bad-token"}"""))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("INVALID_OAUTH_CREDENTIAL"));
    }

    @Test
    void POST_auth_oauth_returns_502_when_the_verifier_upstream_is_unavailable() throws Exception {
        // Arrange
        when(loginUseCase.execute(eq("google"), anyString()))
                .thenThrow(new OAuthVerifierUnavailableException(
                        "google", "certs unreachable", new RuntimeException("boom")));

        // Act + Assert
        mockMvc.perform(post("/auth/oauth/google")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"credential": "tok"}"""))
                .andExpect(status().isBadGateway())
                .andExpect(jsonPath("$.code").value("UPSTREAM_UNAVAILABLE"));
    }

    @Test
    void POST_auth_oauth_returns_400_VALIDATION_FAILED_when_the_credential_field_is_missing() throws Exception {
        // Act + Assert
        mockMvc.perform(post("/auth/oauth/google")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("VALIDATION_FAILED"));

        verifyNoInteractions(loginUseCase);
    }

    @Test
    void POST_auth_oauth_returns_400_VALIDATION_FAILED_when_the_credential_is_empty() throws Exception {
        // Act + Assert
        mockMvc.perform(post("/auth/oauth/google")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"credential": ""}"""))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("VALIDATION_FAILED"));
    }

    @Test
    void POST_auth_oauth_returns_400_MALFORMED_REQUEST_for_an_unreadable_body() throws Exception {
        // Act + Assert
        mockMvc.perform(post("/auth/oauth/google")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("not json"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("MALFORMED_REQUEST"));
    }

    @Test
    void POST_auth_oauth_returns_400_for_a_provider_segment_that_violates_the_regex() throws Exception {
        // Pattern is ^[a-z0-9-]+$, so uppercase / special chars must be rejected
        // at the web layer before the use case is invoked.

        // Act + Assert
        mockMvc.perform(post("/auth/oauth/Google!")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"credential": "x"}"""))
                .andExpect(status().isBadRequest());

        verifyNoInteractions(loginUseCase);
    }

    @Test
    void POST_auth_logout_returns_204_and_an_expiring_cookie() throws Exception {
        // Arrange
        HttpHeaders expire = new HttpHeaders();
        expire.add(HttpHeaders.SET_COOKIE, "session=; Path=/; Max-Age=0; HttpOnly; SameSite=Lax");
        when(sessionService.buildExpiringCookieHeader()).thenReturn(expire);

        // Act + Assert
        mockMvc.perform(post("/auth/logout"))
                .andExpect(status().isNoContent())
                .andExpect(header().string(HttpHeaders.SET_COOKIE,
                        org.hamcrest.Matchers.containsString("Max-Age=0")));

        verify(sessionService).buildExpiringCookieHeader();
    }
}
