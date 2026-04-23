package com.tictactoe.backend.score;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

/**
 * Application service: top-N leaderboard query.
 *
 * <p>Trivial today — a one-liner over the repository — but lives behind a use
 * case so future caching, authorization, or filtering doesn't need to touch
 * the controller.
 */
@Service
public class GetLeaderboardUseCase {

    private final ScoreRepository scoreRepository;

    public GetLeaderboardUseCase(ScoreRepository scoreRepository) {
        this.scoreRepository = scoreRepository;
    }

    @Transactional(readOnly = true)
    public List<LeaderboardEntry> execute() {
        return scoreRepository.topByWins();
    }
}
