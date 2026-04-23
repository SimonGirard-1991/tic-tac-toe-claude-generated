package com.tictactoe.backend.score;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class GetLeaderboardUseCaseTest {

    @Mock private ScoreRepository scoreRepository;
    @InjectMocks private GetLeaderboardUseCase useCase;

    @Test
    void execute_returns_the_repository_entries_as_is() {
        // Arrange
        List<LeaderboardEntry> entries = List.of(
                new LeaderboardEntry("Alice", null, 10),
                new LeaderboardEntry("Bob", "https://pic/bob", 7)
        );
        when(scoreRepository.topByWins()).thenReturn(entries);

        // Act
        List<LeaderboardEntry> result = useCase.execute();

        // Assert
        assertThat(result).containsExactlyElementsOf(entries);
    }

    @Test
    void execute_returns_empty_list_when_no_one_has_played_yet() {
        // Arrange
        when(scoreRepository.topByWins()).thenReturn(List.of());

        // Act
        List<LeaderboardEntry> result = useCase.execute();

        // Assert
        assertThat(result).isEmpty();
    }
}
