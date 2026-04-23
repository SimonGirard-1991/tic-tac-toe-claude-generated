package com.tictactoe.backend.user;

import com.tictactoe.backend.score.Score;
import com.tictactoe.backend.score.ScoreRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Application service: load the current user and their score by id.
 *
 * <p>Throws {@link UserAccountMissingException} if the user has been deleted
 * since the session was minted — the exception handler maps that to 401.
 */
@Service
public class GetCurrentUserUseCase {

    private static final Logger log = LoggerFactory.getLogger(GetCurrentUserUseCase.class);

    private final UserRepository userRepository;
    private final ScoreRepository scoreRepository;

    public GetCurrentUserUseCase(UserRepository userRepository,
                                 ScoreRepository scoreRepository) {
        this.userRepository = userRepository;
        this.scoreRepository = scoreRepository;
    }

    @Transactional(readOnly = true)
    public UserWithScore execute(String userId) {
        User user = userRepository.findById(userId)
                .orElseThrow(() -> new UserAccountMissingException(userId));
        // The login use case guarantees the score row exists. If it's missing
        // here, that's a real DB invariant violation (manual delete, broken
        // migration). Fall back to zero so /me still works, but WARN loudly
        // so on-call sees the drift instead of it being silently papered over.
        Score score = scoreRepository.findByUserId(userId).orElseGet(() -> {
            log.warn("Score row missing for existing user id={} — falling back to zero. "
                    + "Investigate: login use case should have created it.", userId);
            return Score.zero();
        });
        return new UserWithScore(user, score);
    }
}
