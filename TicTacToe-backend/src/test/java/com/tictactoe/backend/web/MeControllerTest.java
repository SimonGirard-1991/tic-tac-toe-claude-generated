package com.tictactoe.backend.web;

import com.tictactoe.backend.score.Score;
import com.tictactoe.backend.session.AuthenticatedUser;
import com.tictactoe.backend.session.SessionService;
import com.tictactoe.backend.user.GetCurrentUserUseCase;
import com.tictactoe.backend.user.User;
import com.tictactoe.backend.user.UserAccountMissingException;
import com.tictactoe.backend.user.UserWithScore;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import java.util.List;

import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(MeController.class)
@AutoConfigureMockMvc(addFilters = false)
class MeControllerTest {

    @Autowired private MockMvc mockMvc;
    @MockitoBean private GetCurrentUserUseCase getCurrentUserUseCase;
    // Not used by this controller, but the @WebMvcTest slice picks up
    // SessionAuthenticationFilter (a @Component on the main-package scan), which
    // transitively needs SessionService. Providing a mock satisfies the wiring
    // without loading the real JWT key material for a test that isn't about
    // session semantics.
    @MockitoBean private SessionService sessionService;

    @BeforeEach
    @AfterEach
    void clearSecurityContext() {
        // Defensive on both sides — the test thread is shared, and a leaked
        // Authentication would silently invalidate the "401 when unauthenticated"
        // test by leaving a principal in place.
        SecurityContextHolder.clearContext();
    }

    @Test
    void GET_me_returns_200_with_the_authenticated_users_data_and_score() throws Exception {
        // Arrange
        authenticateAs("u-1");
        when(getCurrentUserUseCase.execute("u-1")).thenReturn(new UserWithScore(
                new User("u-1", "google", "sub-1",
                        "alice@example.com", "Alice", "https://pic/alice"),
                new Score(7, 2, 1)));

        // Act + Assert
        mockMvc.perform(get("/me"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.user.id").value("u-1"))
                .andExpect(jsonPath("$.user.email").value("alice@example.com"))
                .andExpect(jsonPath("$.user.name").value("Alice"))
                .andExpect(jsonPath("$.user.picture").value("https://pic/alice"))
                .andExpect(jsonPath("$.score.wins").value(7))
                .andExpect(jsonPath("$.score.losses").value(2))
                .andExpect(jsonPath("$.score.draws").value(1));
    }

    @Test
    void GET_me_returns_401_UNAUTHORIZED_when_no_principal_is_set() throws Exception {
        // Act + Assert
        // No authenticateAs() call — AuthenticatedUser.current() throws 401.
        mockMvc.perform(get("/me"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("UNAUTHORIZED"));
    }

    @Test
    void GET_me_returns_401_USER_NO_LONGER_EXISTS_when_the_session_references_a_deleted_user() throws Exception {
        // Arrange
        authenticateAs("u-ghost");
        when(getCurrentUserUseCase.execute("u-ghost"))
                .thenThrow(new UserAccountMissingException("u-ghost"));

        // Act + Assert
        mockMvc.perform(get("/me"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("USER_NO_LONGER_EXISTS"));
    }

    private static void authenticateAs(String userId) {
        SecurityContextHolder.getContext().setAuthentication(
                new UsernamePasswordAuthenticationToken(
                        new AuthenticatedUser(userId), "n/a", List.of()));
    }
}
