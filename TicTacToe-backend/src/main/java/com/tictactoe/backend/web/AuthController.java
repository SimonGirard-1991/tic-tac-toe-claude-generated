package com.tictactoe.backend.web;

import com.google.api.client.googleapis.auth.oauth2.GoogleIdToken;
import com.tictactoe.backend.api.AuthApi;
import com.tictactoe.backend.api.model.GoogleLoginRequest;
import com.tictactoe.backend.api.model.UserWithScore;
import com.tictactoe.backend.auth.GoogleTokenVerifier;
import com.tictactoe.backend.score.Score;
import com.tictactoe.backend.score.ScoreRepository;
import com.tictactoe.backend.session.SessionService;
import com.tictactoe.backend.user.User;
import com.tictactoe.backend.user.UserRepository;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

import java.util.Optional;

@RestController
public class AuthController implements AuthApi {

    private final GoogleTokenVerifier googleTokenVerifier;
    private final SessionService sessionService;
    private final UserRepository userRepository;
    private final ScoreRepository scoreRepository;

    public AuthController(GoogleTokenVerifier googleTokenVerifier,
                          SessionService sessionService,
                          UserRepository userRepository,
                          ScoreRepository scoreRepository) {
        this.googleTokenVerifier = googleTokenVerifier;
        this.sessionService = sessionService;
        this.userRepository = userRepository;
        this.scoreRepository = scoreRepository;
    }

    @Override
    public ResponseEntity<UserWithScore> loginWithGoogle(GoogleLoginRequest request) {
        // A bad/expired Google token is an authentication failure from the
        // upstream (401), not a permission failure (403). Using AccessDeniedException
        // would route through Spring Security's ExceptionTranslationFilter and
        // produce a 403 via the default AccessDeniedHandler — wrong semantics.
        GoogleIdToken.Payload payload = googleTokenVerifier.verify(request.getIdToken())
                .orElseThrow(() -> new ResponseStatusException(
                        HttpStatus.UNAUTHORIZED, "Invalid Google ID token"));

        String googleSub = payload.getSubject();
        String email = payload.getEmail();
        String name = Optional.ofNullable((String) payload.get("name")).orElse(email);
        String picture = (String) payload.get("picture");

        User user = userRepository.upsertByGoogleSub(googleSub, email, name, picture);
        Score score = scoreRepository.findByUserId(user.id()).orElse(Score.zero());

        String jwt = sessionService.issue(user.id());
        return ResponseEntity.ok()
                .headers(sessionService.buildSessionCookieHeader(jwt))
                .body(ApiMappers.toUserWithScore(user, score));
    }

    @Override
    public ResponseEntity<Void> logout() {
        return ResponseEntity.noContent()
                .headers(sessionService.buildExpiringCookieHeader())
                .build();
    }
}
