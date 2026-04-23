package com.tictactoe.backend.auth;

import com.google.api.client.googleapis.auth.oauth2.GoogleIdToken;
import com.tictactoe.backend.score.Score;
import com.tictactoe.backend.score.ScoreRepository;
import com.tictactoe.backend.session.SessionService;
import com.tictactoe.backend.user.User;
import com.tictactoe.backend.user.UserRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

import java.util.Optional;

/**
 * Application service: orchestrates a Google sign-in.
 *
 * <p>Steps:
 * <ol>
 *   <li>Verify the Google ID token (network I/O — runs <em>outside</em> any
 *       transaction so we don't hold a Hikari connection across a call to
 *       Google's certs endpoint).</li>
 *   <li>In a single transaction: upsert the user, ensure the score row exists,
 *       read the score back.</li>
 *   <li>Issue a session JWT (CPU only — outside the transaction).</li>
 * </ol>
 *
 * <p>Why a programmatic {@link TransactionTemplate} instead of
 * {@code @Transactional} on the whole method: the verifier call can stall on a
 * cold-cert hit; with our SQLite pool of 1 that would serialise every login
 * behind every Google round-trip. Splitting transaction scope is the fix; the
 * proxy-based {@code @Transactional} can't express "this slice of one method"
 * without self-invocation tricks.
 */
@Service
public class LoginWithGoogleUseCase {

    private final GoogleTokenVerifier googleTokenVerifier;
    private final UserRepository userRepository;
    private final ScoreRepository scoreRepository;
    private final SessionService sessionService;
    private final TransactionTemplate transactionTemplate;

    public LoginWithGoogleUseCase(GoogleTokenVerifier googleTokenVerifier,
                                  UserRepository userRepository,
                                  ScoreRepository scoreRepository,
                                  SessionService sessionService,
                                  PlatformTransactionManager transactionManager) {
        this.googleTokenVerifier = googleTokenVerifier;
        this.userRepository = userRepository;
        this.scoreRepository = scoreRepository;
        this.sessionService = sessionService;
        this.transactionTemplate = new TransactionTemplate(transactionManager);
    }

    public Result execute(String idToken) {
        // (1) Verify — outside any transaction.
        GoogleIdToken.Payload payload = googleTokenVerifier.verify(idToken)
                .orElseThrow(InvalidGoogleTokenException::new);

        String googleSub = payload.getSubject();
        String email = payload.getEmail();
        String name = Optional.ofNullable((String) payload.get("name")).orElse(email);
        String picture = (String) payload.get("picture");

        // (2) DB work — single transaction.
        UserAndScore persisted = transactionTemplate.execute(status -> {
            User u = userRepository.upsertByGoogleSub(googleSub, email, name, picture);
            scoreRepository.ensureRowExists(u.id());
            Score s = scoreRepository.findByUserId(u.id())
                    .orElseThrow(() -> new IllegalStateException(
                            "Score row missing immediately after ensureRowExists for user "
                                    + u.id() + " — DB invariant broken"));
            return new UserAndScore(u, s);
        });
        // TransactionTemplate.execute is annotated @Nullable; in practice our
        // callback never returns null, so collapse it for the rest of the
        // method.
        UserAndScore result = Optional.ofNullable(persisted)
                .orElseThrow(() -> new IllegalStateException("Login transaction returned null"));

        // (3) Sign JWT — outside the transaction.
        String sessionToken = sessionService.issue(result.user().id());
        return new Result(result.user(), result.score(), sessionToken);
    }

    /** Internal carrier so the transactional callback can return both values. */
    private record UserAndScore(User user, Score score) {}

    /**
     * Output of a successful login. The session token is the raw JWT — the
     * controller is responsible for putting it into a cookie.
     */
    public record Result(User user, Score score, String sessionToken) {}
}
