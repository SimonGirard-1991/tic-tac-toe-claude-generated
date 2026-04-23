package com.tictactoe.backend.web;

import com.tictactoe.backend.api.AuthApi;
import com.tictactoe.backend.api.model.GoogleLoginRequestDTO;
import com.tictactoe.backend.api.model.UserWithScoreDTO;
import com.tictactoe.backend.auth.LoginWithGoogleUseCase;
import com.tictactoe.backend.session.SessionService;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.RestController;

/**
 * HTTP plumbing for the {@code /auth/*} endpoints. Holds no business logic and
 * touches no repositories — orchestration lives in {@link LoginWithGoogleUseCase}.
 *
 * <p>{@link SessionService} is consumed only for cookie-header construction,
 * which is a transport concern, not domain logic.
 */
@RestController
public class AuthController implements AuthApi {

    private final LoginWithGoogleUseCase loginWithGoogleUseCase;
    private final SessionService sessionService;

    public AuthController(LoginWithGoogleUseCase loginWithGoogleUseCase,
                          SessionService sessionService) {
        this.loginWithGoogleUseCase = loginWithGoogleUseCase;
        this.sessionService = sessionService;
    }

    @Override
    public ResponseEntity<UserWithScoreDTO> loginWithGoogle(GoogleLoginRequestDTO request) {
        LoginWithGoogleUseCase.Result result =
                loginWithGoogleUseCase.execute(request.getIdToken());
        return ResponseEntity.ok()
                .headers(sessionService.buildSessionCookieHeader(result.sessionToken()))
                .body(ApiMappers.toUserWithScore(result.user(), result.score()));
    }

    @Override
    public ResponseEntity<Void> logout() {
        // Stateless JWT — nothing to revoke server-side. Clearing the cookie is
        // the entire transport-level effect of logout, so this stays in the
        // controller (no use case needed).
        return ResponseEntity.noContent()
                .headers(sessionService.buildExpiringCookieHeader())
                .build();
    }
}
