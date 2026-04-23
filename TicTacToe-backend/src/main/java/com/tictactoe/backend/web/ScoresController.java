package com.tictactoe.backend.web;

import com.tictactoe.backend.api.ScoresApi;
import com.tictactoe.backend.api.model.LeaderboardEntryDTO;
import com.tictactoe.backend.api.model.ResultRequestDTO;
import com.tictactoe.backend.api.model.ScoreDTO;
import com.tictactoe.backend.score.GetLeaderboardUseCase;
import com.tictactoe.backend.score.RecordGameResultUseCase;
import com.tictactoe.backend.session.AuthenticatedUser;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/**
 * HTTP plumbing for the {@code /scores/*} endpoints. No repositories, no
 * orchestration — calls a use case, maps the result.
 */
@RestController
public class ScoresController implements ScoresApi {

    private final RecordGameResultUseCase recordGameResultUseCase;
    private final GetLeaderboardUseCase getLeaderboardUseCase;

    public ScoresController(RecordGameResultUseCase recordGameResultUseCase,
                            GetLeaderboardUseCase getLeaderboardUseCase) {
        this.recordGameResultUseCase = recordGameResultUseCase;
        this.getLeaderboardUseCase = getLeaderboardUseCase;
    }

    @Override
    public ResponseEntity<ScoreDTO> recordResult(ResultRequestDTO request) {
        AuthenticatedUser principal = AuthenticatedUser.current();
        com.tictactoe.backend.score.Score updated = recordGameResultUseCase.execute(
                principal.userId(),
                ApiMappers.toDomain(request.getResult())
        );
        return ResponseEntity.ok(ApiMappers.toScore(updated));
    }

    @Override
    public ResponseEntity<List<LeaderboardEntryDTO>> getLeaderboard() {
        List<LeaderboardEntryDTO> entries = getLeaderboardUseCase.execute().stream()
                .map(ApiMappers::toLeaderboardEntry)
                .toList();
        return ResponseEntity.ok(entries);
    }
}
