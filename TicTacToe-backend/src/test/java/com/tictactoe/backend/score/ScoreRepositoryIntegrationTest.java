package com.tictactoe.backend.score;

import com.tictactoe.backend.testsupport.SqliteTestDatabase;
import com.tictactoe.backend.user.User;
import com.tictactoe.backend.user.UserAccountMissingException;
import com.tictactoe.backend.user.UserRepository;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestInstance;
import org.junit.jupiter.api.TestInstance.Lifecycle;
import org.jooq.exception.DataAccessException;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * Integration tests for {@link ScoreRepository} against a real embedded SQLite
 * database. Covers the counter-increment, the CHECK (>= 0) constraints, the
 * idempotent row-bootstrap, and the leaderboard join — all things a mock
 * couldn't exercise without re-implementing SQLite.
 */
@TestInstance(Lifecycle.PER_CLASS)
class ScoreRepositoryIntegrationTest {

    private static SqliteTestDatabase db;
    private ScoreRepository scoreRepository;
    private UserRepository userRepository;

    @BeforeAll
    void createDatabase() {
        db = SqliteTestDatabase.create();
    }

    @AfterAll
    void tearDown() {
        db.close();
    }

    @BeforeEach
    void resetState() {
        db.truncateAll();
        scoreRepository = new ScoreRepository(db.dsl());
        userRepository = new UserRepository(db.dsl());
    }

    @Test
    void findByUserId_returns_empty_when_no_score_row_has_been_created() {
        // Act + Assert
        assertThat(scoreRepository.findByUserId("no-such-user")).isEmpty();
    }

    @Test
    void ensureRowExists_creates_a_zero_score_row_on_first_call() {
        // Arrange
        User u = seedUser("sub-1");

        // Act
        scoreRepository.ensureRowExists(u.id());

        // Assert
        assertThat(scoreRepository.findByUserId(u.id())).hasValue(Score.zero());
    }

    @Test
    void ensureRowExists_is_idempotent_on_subsequent_calls() {
        // Arrange
        User u = seedUser("sub-1");
        scoreRepository.ensureRowExists(u.id());
        // Play a game so the score is no longer zero — a second ensureRowExists
        // must NOT clobber it back to zero.
        scoreRepository.incrementResult(u.id(), GameResult.WIN);

        // Act
        scoreRepository.ensureRowExists(u.id());

        // Assert
        assertThat(scoreRepository.findByUserId(u.id())).hasValue(new Score(1, 0, 0));
    }

    @Test
    void incrementResult_WIN_increments_only_the_wins_counter() {
        // Arrange
        User u = seedUser("sub-1");
        scoreRepository.ensureRowExists(u.id());

        // Act
        Score after = scoreRepository.incrementResult(u.id(), GameResult.WIN);

        // Assert
        assertThat(after).isEqualTo(new Score(1, 0, 0));
    }

    @Test
    void incrementResult_LOSS_increments_only_the_losses_counter() {
        // Arrange
        User u = seedUser("sub-1");
        scoreRepository.ensureRowExists(u.id());

        // Act
        Score after = scoreRepository.incrementResult(u.id(), GameResult.LOSS);

        // Assert
        assertThat(after).isEqualTo(new Score(0, 1, 0));
    }

    @Test
    void incrementResult_DRAW_increments_only_the_draws_counter() {
        // Arrange
        User u = seedUser("sub-1");
        scoreRepository.ensureRowExists(u.id());

        // Act
        Score after = scoreRepository.incrementResult(u.id(), GameResult.DRAW);

        // Assert
        assertThat(after).isEqualTo(new Score(0, 0, 1));
    }

    @Test
    void incrementResult_accumulates_across_multiple_games() {
        // Arrange
        User u = seedUser("sub-1");
        scoreRepository.ensureRowExists(u.id());

        // Act
        scoreRepository.incrementResult(u.id(), GameResult.WIN);
        scoreRepository.incrementResult(u.id(), GameResult.WIN);
        scoreRepository.incrementResult(u.id(), GameResult.LOSS);
        Score after = scoreRepository.incrementResult(u.id(), GameResult.DRAW);

        // Assert
        assertThat(after).isEqualTo(new Score(2, 1, 1));
    }

    @Test
    void incrementResult_throws_UserAccountMissingException_when_no_score_row_exists() {
        // The use case guarantees this is bootstrapped; guard the branch anyway.

        // Act + Assert
        assertThatThrownBy(() -> scoreRepository.incrementResult("ghost", GameResult.WIN))
                .isInstanceOf(UserAccountMissingException.class)
                .extracting("userId")
                .isEqualTo("ghost");
    }

    @Test
    void topByWins_returns_empty_list_when_no_users_have_played() {
        // Act + Assert
        assertThat(scoreRepository.topByWins()).isEmpty();
    }

    @Test
    void topByWins_orders_by_wins_desc_then_name_asc_and_caps_at_ten_entries() {
        // Arrange
        // Seed 12 users with distinct win counts to cover the LIMIT 10. The two
        // lowest win counts must be excluded.
        for (int i = 0; i < 12; i++) {
            User u = seedUser("sub-" + i, "User" + String.format("%02d", i));
            scoreRepository.ensureRowExists(u.id());
            for (int w = 0; w < i; w++) {
                scoreRepository.incrementResult(u.id(), GameResult.WIN);
            }
        }

        // Act
        List<LeaderboardEntry> top = scoreRepository.topByWins();

        // Assert
        assertThat(top).hasSize(10);
        // Highest wins first (User11 with 11 wins, User10 with 10, ...).
        assertThat(top.get(0).name()).isEqualTo("User11");
        assertThat(top.get(0).wins()).isEqualTo(11);
        assertThat(top.get(9).name()).isEqualTo("User02");
        assertThat(top.get(9).wins()).isEqualTo(2);
    }

    @Test
    void topByWins_breaks_ties_alphabetically_by_name_ascending() {
        // Arrange
        User c = seedUser("sub-c", "Charlie");
        User a = seedUser("sub-a", "Alice");
        User b = seedUser("sub-b", "Bob");
        for (User u : List.of(c, a, b)) {
            scoreRepository.ensureRowExists(u.id());
            scoreRepository.incrementResult(u.id(), GameResult.WIN);
        }

        // Act
        List<LeaderboardEntry> top = scoreRepository.topByWins();

        // Assert
        assertThat(top).extracting(LeaderboardEntry::name)
                .containsExactly("Alice", "Bob", "Charlie");
    }

    @Test
    void schema_enforces_non_negative_wins_via_a_CHECK_constraint() {
        // Arrange
        User u = seedUser("sub-1");
        scoreRepository.ensureRowExists(u.id());

        // Act + Assert
        // Bypass the repository to prove the DB-level guard is real, not just
        // a Java-side check.
        assertThatThrownBy(() -> db.dsl()
                .update(com.tictactoe.backend.jooq.Tables.SCORES)
                .set(com.tictactoe.backend.jooq.Tables.SCORES.WINS, -1)
                .where(com.tictactoe.backend.jooq.Tables.SCORES.USER_ID.eq(u.id()))
                .execute()
        ).isInstanceOf(DataAccessException.class);
    }

    @Test
    void deleting_a_user_cascades_to_their_score_row() {
        // Documents the FK ON DELETE CASCADE. Relevant once a "delete account"
        // flow is added. FK enforcement is asserted at setup in
        // SqliteTestDatabase.create() — if the pragma ever regresses to OFF,
        // this test would silently pass without it, so we guard there instead
        // of here.

        // Arrange
        User u = seedUser("sub-1");
        scoreRepository.ensureRowExists(u.id());
        assertThat(scoreRepository.findByUserId(u.id())).isPresent();

        // Act
        db.dsl().deleteFrom(com.tictactoe.backend.jooq.Tables.USERS)
                .where(com.tictactoe.backend.jooq.Tables.USERS.ID.eq(u.id()))
                .execute();

        // Assert
        assertThat(scoreRepository.findByUserId(u.id())).isEmpty();
    }

    // ---------- helpers ----------

    private User seedUser(String subject) {
        return seedUser(subject, "Name-" + subject);
    }

    private User seedUser(String subject, String name) {
        return userRepository.upsertByProviderSubject(
                "google", subject, subject + "@example.com", name, null);
    }
}
