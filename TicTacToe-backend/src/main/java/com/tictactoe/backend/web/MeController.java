package com.tictactoe.backend.web;

import com.tictactoe.backend.api.MeApi;
import com.tictactoe.backend.api.model.UserWithScore;
import com.tictactoe.backend.score.Score;
import com.tictactoe.backend.score.ScoreRepository;
import com.tictactoe.backend.session.AuthenticatedUser;
import com.tictactoe.backend.user.User;
import com.tictactoe.backend.user.UserRepository;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

import static org.springframework.http.HttpStatus.UNAUTHORIZED;

@RestController
public class MeController implements MeApi {

    private final UserRepository userRepository;
    private final ScoreRepository scoreRepository;

    public MeController(UserRepository userRepository, ScoreRepository scoreRepository) {
        this.userRepository = userRepository;
        this.scoreRepository = scoreRepository;
    }

    @Override
    public ResponseEntity<UserWithScore> getMe() {
        AuthenticatedUser principal = AuthenticatedUser.current();
        User user = userRepository.findById(principal.userId())
                .orElseThrow(() -> new ResponseStatusException(UNAUTHORIZED, "User no longer exists"));
        Score score = scoreRepository.findByUserId(user.id()).orElse(Score.zero());
        return ResponseEntity.ok(ApiMappers.toUserWithScore(user, score));
    }
}
