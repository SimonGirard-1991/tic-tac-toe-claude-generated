package com.tictactoe.backend.web;

import com.tictactoe.backend.api.ScoresApi;
import com.tictactoe.backend.api.model.LeaderboardEntry;
import com.tictactoe.backend.api.model.ResultRequest;
import com.tictactoe.backend.api.model.Score;
import com.tictactoe.backend.score.GameResult;
import com.tictactoe.backend.score.ScoreRepository;
import com.tictactoe.backend.session.AuthenticatedUser;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
public class ScoresController implements ScoresApi {

    private final ScoreRepository scoreRepository;

    public ScoresController(ScoreRepository scoreRepository) {
        this.scoreRepository = scoreRepository;
    }

    @Override
    public ResponseEntity<Score> recordResult(ResultRequest request) {
        AuthenticatedUser principal = AuthenticatedUser.current();
        GameResult domainResult = mapResult(request.getResult());
        com.tictactoe.backend.score.Score updated =
                scoreRepository.incrementResult(principal.userId(), domainResult);
        return ResponseEntity.ok(ApiMappers.toScore(updated));
    }

    @Override
    public ResponseEntity<List<LeaderboardEntry>> getLeaderboard() {
        List<LeaderboardEntry> entries = scoreRepository.topByWins().stream()
                .map(ApiMappers::toLeaderboardEntry)
                .toList();
        return ResponseEntity.ok(entries);
    }

    private static GameResult mapResult(ResultRequest.ResultEnum apiEnum) {
        return switch (apiEnum) {
            case WIN  -> GameResult.WIN;
            case LOSS -> GameResult.LOSS;
            case DRAW -> GameResult.DRAW;
        };
    }
}
