package com.tictactoe.backend.user;

import com.tictactoe.backend.score.Score;
import com.tictactoe.backend.score.ScoreRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class GetCurrentUserUseCaseTest {

    @Mock private UserRepository userRepository;
    @Mock private ScoreRepository scoreRepository;
    @InjectMocks private GetCurrentUserUseCase useCase;

    @Test
    void execute_returns_the_user_with_their_persisted_score() {
        // Arrange
        User user = new User("u-1", "google", "sub-1",
                "alice@example.com", "Alice", null);
        when(userRepository.getById("u-1")).thenReturn(user);
        when(scoreRepository.findByUserId("u-1")).thenReturn(Optional.of(new Score(7, 2, 3)));

        // Act
        UserWithScore result = useCase.execute("u-1");

        // Assert
        assertThat(result.user()).isEqualTo(user);
        assertThat(result.score()).isEqualTo(new Score(7, 2, 3));
    }

    @Test
    void execute_propagates_UserAccountMissingException_when_the_user_row_is_gone() {
        // Arrange
        when(userRepository.getById("u-gone"))
                .thenThrow(new UserAccountMissingException("u-gone"));

        // Act + Assert
        assertThatThrownBy(() -> useCase.execute("u-gone"))
                .isInstanceOf(UserAccountMissingException.class)
                .extracting("userId")
                .isEqualTo("u-gone");
    }

    @Test
    void execute_falls_back_to_zero_score_when_user_exists_but_score_row_is_missing() {
        // /me must still work when the DB invariant (score row exists for every
        // user) has been violated — but the log line below the fallback is the
        // real signal; here we only assert on the observable behaviour.

        // Arrange
        User user = new User("u-2", "google", "sub-2",
                "bob@example.com", "Bob", null);
        when(userRepository.getById("u-2")).thenReturn(user);
        when(scoreRepository.findByUserId("u-2")).thenReturn(Optional.empty());

        // Act
        UserWithScore result = useCase.execute("u-2");

        // Assert
        assertThat(result.user()).isEqualTo(user);
        assertThat(result.score()).isEqualTo(Score.zero());
    }
}
