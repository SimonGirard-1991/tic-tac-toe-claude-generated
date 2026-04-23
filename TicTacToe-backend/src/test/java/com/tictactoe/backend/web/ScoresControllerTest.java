package com.tictactoe.backend.web;

import com.tictactoe.backend.score.GameResult;
import com.tictactoe.backend.score.GetLeaderboardUseCase;
import com.tictactoe.backend.score.LeaderboardEntry;
import com.tictactoe.backend.score.RecordGameResultUseCase;
import com.tictactoe.backend.score.Score;
import com.tictactoe.backend.session.AuthenticatedUser;
import com.tictactoe.backend.session.SessionService;
import com.tictactoe.backend.user.UserAccountMissingException;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.http.MediaType;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import java.util.List;

import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(ScoresController.class)
@AutoConfigureMockMvc(addFilters = false)
class ScoresControllerTest {

    @Autowired private MockMvc mockMvc;
    @MockitoBean private RecordGameResultUseCase recordGameResultUseCase;
    @MockitoBean private GetLeaderboardUseCase getLeaderboardUseCase;
    // Transitive dependency of SessionAuthenticationFilter picked up by the
    // slice; mocked to avoid loading real JWT key material.
    @MockitoBean private SessionService sessionService;

    @BeforeEach
    @AfterEach
    void clearSecurityContext() {
        // Defensive on both sides: the test thread is shared across tests, and
        // a previously leaked Authentication would silently turn a "401 when
        // unauthenticated" test into a happy-path 200.
        SecurityContextHolder.clearContext();
    }

    @Test
    void POST_scores_result_records_a_WIN_and_returns_the_updated_cumulative_score() throws Exception {
        // Arrange
        authenticateAs("u-1");
        when(recordGameResultUseCase.execute("u-1", GameResult.WIN))
                .thenReturn(new Score(5, 2, 1));

        // Act + Assert
        mockMvc.perform(post("/scores/result")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"result": "WIN"}"""))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.wins").value(5))
                .andExpect(jsonPath("$.losses").value(2))
                .andExpect(jsonPath("$.draws").value(1));
    }

    @Test
    void POST_scores_result_returns_400_for_an_unknown_result_enum_value() throws Exception {
        // Arrange
        authenticateAs("u-1");

        // Act + Assert
        mockMvc.perform(post("/scores/result")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"result": "FORFEIT"}"""))
                .andExpect(status().isBadRequest());

        verifyNoInteractions(recordGameResultUseCase);
    }

    @Test
    void POST_scores_result_returns_400_when_the_result_field_is_missing() throws Exception {
        // Arrange
        authenticateAs("u-1");

        // Act + Assert
        mockMvc.perform(post("/scores/result")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("VALIDATION_FAILED"));
    }

    @Test
    void POST_scores_result_returns_401_when_no_principal_is_set() throws Exception {
        // Act + Assert
        mockMvc.perform(post("/scores/result")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"result": "WIN"}"""))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("UNAUTHORIZED"));
    }

    @Test
    void POST_scores_result_returns_401_USER_NO_LONGER_EXISTS_when_the_user_row_is_gone() throws Exception {
        // Arrange
        authenticateAs("u-ghost");
        when(recordGameResultUseCase.execute("u-ghost", GameResult.LOSS))
                .thenThrow(new UserAccountMissingException("u-ghost"));

        // Act + Assert
        mockMvc.perform(post("/scores/result")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"result": "LOSS"}"""))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("USER_NO_LONGER_EXISTS"));
    }

    @Test
    void GET_leaderboard_returns_200_with_an_ordered_list_of_entries() throws Exception {
        // Arrange
        authenticateAs("u-1");
        when(getLeaderboardUseCase.execute()).thenReturn(List.of(
                new LeaderboardEntry("Alice", "https://pic/alice", 10),
                new LeaderboardEntry("Bob", null, 7)
        ));

        // Act + Assert
        mockMvc.perform(get("/leaderboard"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].name").value("Alice"))
                .andExpect(jsonPath("$[0].wins").value(10))
                .andExpect(jsonPath("$[0].picture").value("https://pic/alice"))
                .andExpect(jsonPath("$[1].name").value("Bob"))
                .andExpect(jsonPath("$[1].wins").value(7))
                .andExpect(jsonPath("$[1].picture").doesNotExist());
    }

    @Test
    void GET_leaderboard_returns_200_with_an_empty_array_when_nobody_has_played_yet() throws Exception {
        // Arrange
        authenticateAs("u-1");
        when(getLeaderboardUseCase.execute()).thenReturn(List.of());

        // Act + Assert
        mockMvc.perform(get("/leaderboard"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(0));
    }

    // Note: there is deliberately no "401 when unauthenticated for /leaderboard"
    // test at this layer. GET /leaderboard is enforced by SecurityConfig
    // (`anyRequest().authenticated()`), not by the controller — unlike
    // POST /scores/result which reads AuthenticatedUser.current() directly.
    // A slice test with `addFilters = false` can't exercise that edge; it's
    // covered by the SecurityConfig at runtime and would belong in a full
    // security integration test if ever added.

    private static void authenticateAs(String userId) {
        SecurityContextHolder.getContext().setAuthentication(
                new UsernamePasswordAuthenticationToken(
                        new AuthenticatedUser(userId), "n/a", List.of()));
    }
}
