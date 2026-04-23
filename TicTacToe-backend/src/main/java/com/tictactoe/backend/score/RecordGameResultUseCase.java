package com.tictactoe.backend.score;

import com.tictactoe.backend.user.UserAccountMissingException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Application service: record one game result for a user.
 *
 * <p>The increment is a single SQL statement, so the transactional boundary is
 * mostly bookkeeping today — but keeping it here means the day idempotency,
 * audit logging, or cross-aggregate updates land, they have an obvious home
 * that isn't the controller.
 */
@Service
public class RecordGameResultUseCase {

    private final ScoreRepository scoreRepository;

    public RecordGameResultUseCase(ScoreRepository scoreRepository) {
        this.scoreRepository = scoreRepository;
    }

    @Transactional
    public Score execute(String userId, GameResult result) {
        return scoreRepository.incrementResult(userId, result)
                .orElseThrow(() -> new UserAccountMissingException(userId));
    }
}
