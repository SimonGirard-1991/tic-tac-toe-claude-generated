package com.tictactoe.backend.web;

import com.tictactoe.backend.api.MeApi;
import com.tictactoe.backend.api.model.UserWithScoreDTO;
import com.tictactoe.backend.session.AuthenticatedUser;
import com.tictactoe.backend.user.GetCurrentUserUseCase;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.RestController;

/**
 * HTTP plumbing for {@code GET /me}. The principal lookup
 * ({@link AuthenticatedUser#current()}) is a Spring-Security boundary concern
 * and stays in the controller; everything else is delegated.
 */
@RestController
public class MeController implements MeApi {

    private final GetCurrentUserUseCase getCurrentUserUseCase;

    public MeController(GetCurrentUserUseCase getCurrentUserUseCase) {
        this.getCurrentUserUseCase = getCurrentUserUseCase;
    }

    @Override
    public ResponseEntity<UserWithScoreDTO> getMe() {
        AuthenticatedUser principal = AuthenticatedUser.current();
        com.tictactoe.backend.user.UserWithScore result =
                getCurrentUserUseCase.execute(principal.userId());
        return ResponseEntity.ok(ApiMappers.toUserWithScore(result.user(), result.score()));
    }
}
