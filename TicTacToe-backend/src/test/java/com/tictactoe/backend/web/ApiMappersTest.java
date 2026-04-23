package com.tictactoe.backend.web;

import com.tictactoe.backend.api.model.LeaderboardEntryDTO;
import com.tictactoe.backend.api.model.ResultRequestDTO;
import com.tictactoe.backend.api.model.ScoreDTO;
import com.tictactoe.backend.api.model.UserDTO;
import com.tictactoe.backend.api.model.UserWithScoreDTO;
import com.tictactoe.backend.score.GameResult;
import com.tictactoe.backend.score.LeaderboardEntry;
import com.tictactoe.backend.score.Score;
import com.tictactoe.backend.user.User;
import org.junit.jupiter.api.Test;

import java.net.URI;

import static org.assertj.core.api.Assertions.assertThat;

class ApiMappersTest {

    @Test
    void toUser_copies_all_fields_and_parses_the_picture_as_a_uri() {
        // Arrange
        User domain = new User("u-1", "google", "sub-1",
                "alice@example.com", "Alice", "https://pic/alice");

        // Act
        UserDTO dto = ApiMappers.toUser(domain);

        // Assert
        assertThat(dto.getId()).isEqualTo("u-1");
        assertThat(dto.getEmail()).isEqualTo("alice@example.com");
        assertThat(dto.getName()).isEqualTo("Alice");
        assertThat(dto.getPicture()).isEqualTo(URI.create("https://pic/alice"));
    }

    @Test
    void toUser_drops_a_null_picture_rather_than_failing() {
        // Arrange
        User domain = new User("u-2", "google", "sub-2",
                "bob@example.com", "Bob", null);

        // Act
        UserDTO dto = ApiMappers.toUser(domain);

        // Assert
        assertThat(dto.getPicture()).isNull();
    }

    @Test
    void toUser_drops_a_blank_picture() {
        // Arrange
        User domain = new User("u-3", "google", "sub-3",
                "c@example.com", "C", "   ");

        // Act + Assert
        assertThat(ApiMappers.toUser(domain).getPicture()).isNull();
    }

    @Test
    void toUser_drops_an_unparseable_picture_rather_than_failing_the_whole_response() {
        // Google occasionally returns URLs with unencoded characters. Dropping
        // the field is preferred to 500-ing the entire /me call.

        // Arrange
        User domain = new User("u-4", "google", "sub-4",
                "d@example.com", "D", "not a uri with spaces <>");

        // Act + Assert
        assertThat(ApiMappers.toUser(domain).getPicture()).isNull();
    }

    @Test
    void toScore_copies_every_counter() {
        // Act
        ScoreDTO dto = ApiMappers.toScore(new Score(4, 2, 1));

        // Assert
        assertThat(dto.getWins()).isEqualTo(4);
        assertThat(dto.getLosses()).isEqualTo(2);
        assertThat(dto.getDraws()).isEqualTo(1);
    }

    @Test
    void toUserWithScore_combines_both_sides() {
        // Arrange
        User user = new User("u-1", "google", "sub-1",
                "a@example.com", "Alice", null);

        // Act
        UserWithScoreDTO dto = ApiMappers.toUserWithScore(user, new Score(1, 0, 0));

        // Assert
        assertThat(dto.getUser().getId()).isEqualTo("u-1");
        assertThat(dto.getScore().getWins()).isEqualTo(1);
    }

    @Test
    void toLeaderboardEntry_copies_name_wins_and_parses_the_picture() {
        // Act
        LeaderboardEntryDTO dto = ApiMappers.toLeaderboardEntry(
                new LeaderboardEntry("Alice", "https://pic/alice", 10));

        // Assert
        assertThat(dto.getName()).isEqualTo("Alice");
        assertThat(dto.getWins()).isEqualTo(10);
        assertThat(dto.getPicture()).isEqualTo(URI.create("https://pic/alice"));
    }

    @Test
    void toLeaderboardEntry_drops_a_null_picture() {
        // Act
        LeaderboardEntryDTO dto = ApiMappers.toLeaderboardEntry(
                new LeaderboardEntry("Alice", null, 10));

        // Assert
        assertThat(dto.getPicture()).isNull();
    }

    @Test
    void toDomain_maps_every_api_enum_to_the_matching_domain_enum() {
        // Act + Assert
        assertThat(ApiMappers.toDomain(ResultRequestDTO.ResultEnum.WIN)).isEqualTo(GameResult.WIN);
        assertThat(ApiMappers.toDomain(ResultRequestDTO.ResultEnum.LOSS)).isEqualTo(GameResult.LOSS);
        assertThat(ApiMappers.toDomain(ResultRequestDTO.ResultEnum.DRAW)).isEqualTo(GameResult.DRAW);
    }
}
