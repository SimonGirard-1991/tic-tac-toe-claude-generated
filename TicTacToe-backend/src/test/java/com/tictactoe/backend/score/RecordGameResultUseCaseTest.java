package com.tictactoe.backend.score;

import com.tictactoe.backend.user.UserAccountMissingException;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class RecordGameResultUseCaseTest {

    @Mock private ScoreRepository scoreRepository;
    @InjectMocks private RecordGameResultUseCase useCase;

    @Test
    void execute_delegates_to_the_repository_and_returns_the_updated_score() {
        // Arrange
        when(scoreRepository.incrementResult("u-1", GameResult.WIN))
                .thenReturn(new Score(5, 2, 1));

        // Act
        Score result = useCase.execute("u-1", GameResult.WIN);

        // Assert
        assertThat(result).isEqualTo(new Score(5, 2, 1));
        verify(scoreRepository).incrementResult("u-1", GameResult.WIN);
    }

    @Test
    void execute_propagates_UserAccountMissingException_when_the_user_is_gone() {
        // Arrange
        when(scoreRepository.incrementResult("u-gone", GameResult.LOSS))
                .thenThrow(new UserAccountMissingException("u-gone"));

        // Act + Assert
        assertThatThrownBy(() -> useCase.execute("u-gone", GameResult.LOSS))
                .isInstanceOf(UserAccountMissingException.class);
    }
}
