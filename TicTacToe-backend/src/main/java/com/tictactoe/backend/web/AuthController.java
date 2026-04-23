package com.tictactoe.backend.web;

import com.tictactoe.backend.api.AuthApi;
import com.tictactoe.backend.api.model.OAuthLoginRequestDTO;
import com.tictactoe.backend.api.model.UserWithScoreDTO;
import com.tictactoe.backend.auth.LoginWithOAuthProviderUseCase;
import com.tictactoe.backend.session.SessionService;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.RestController;

/**
 * HTTP plumbing for the {@code /auth/*} endpoints. Holds no business logic and
 * touches no repositories — orchestration lives in
 * {@link LoginWithOAuthProviderUseCase}.
 *
 * <p>Provider-agnostic: adding a new OAuth provider never changes this class.
 * The {@code provider} path parameter is forwarded as-is to the use case,
 * which dispatches via the {@code OAuthCredentialVerifiers} registry.
 *
 * <p>{@link SessionService} is consumed only for cookie-header construction,
 * which is a transport concern, not domain logic.
 */
@RestController
public class AuthController implements AuthApi {

    private final LoginWithOAuthProviderUseCase loginUseCase;
    private final SessionService sessionService;

    public AuthController(LoginWithOAuthProviderUseCase loginUseCase,
                          SessionService sessionService) {
        this.loginUseCase = loginUseCase;
        this.sessionService = sessionService;
    }

    @Override
    public ResponseEntity<UserWithScoreDTO> loginWithOAuthProvider(String provider,
                                                                   OAuthLoginRequestDTO request) {
        LoginWithOAuthProviderUseCase.Result result =
                loginUseCase.execute(provider, request.getCredential());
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
