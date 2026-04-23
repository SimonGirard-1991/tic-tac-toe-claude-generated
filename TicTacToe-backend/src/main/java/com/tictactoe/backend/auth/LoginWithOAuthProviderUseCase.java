package com.tictactoe.backend.auth;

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
 * Application service: orchestrates an OAuth/OIDC sign-in for any supported
 * provider. Provider-agnostic by design — adding a new provider is a pure
 * adapter addition and does not change this class.
 *
 * <p>Steps:
 * <ol>
 *   <li>Resolve the verifier for the requested provider (unknown → 400 via
 *       {@link UnknownOAuthProviderException}).</li>
 *   <li>Verify the credential (network I/O — runs <em>outside</em> any
 *       transaction so we don't hold a Hikari connection across the upstream
 *       round-trip).</li>
 *   <li>In a single transaction: upsert the user by
 *       {@code (provider, providerSubject)}, ensure the score row exists,
 *       read the score back.</li>
 *   <li>Issue a session JWT (CPU only — outside the transaction).</li>
 * </ol>
 *
 * <p>Why a programmatic {@link TransactionTemplate} instead of
 * {@code @Transactional} on the whole method: the verifier call can stall on
 * a cold-cert hit; with our SQLite pool of 1 that would serialise every login
 * behind every upstream round-trip. Splitting transaction scope is the fix;
 * the proxy-based {@code @Transactional} can't express "this slice of one
 * method" without self-invocation tricks.
 */
@Service
public class LoginWithOAuthProviderUseCase {

    private final OAuthCredentialVerifiers verifiers;
    private final UserRepository userRepository;
    private final ScoreRepository scoreRepository;
    private final SessionService sessionService;
    private final TransactionTemplate transactionTemplate;

    public LoginWithOAuthProviderUseCase(OAuthCredentialVerifiers verifiers,
                                         UserRepository userRepository,
                                         ScoreRepository scoreRepository,
                                         SessionService sessionService,
                                         PlatformTransactionManager transactionManager) {
        this.verifiers = verifiers;
        this.userRepository = userRepository;
        this.scoreRepository = scoreRepository;
        this.sessionService = sessionService;
        this.transactionTemplate = new TransactionTemplate(transactionManager);
    }

    public Result execute(String provider, String credential) {
        // (1) Resolve verifier. Unknown provider → 400.
        OAuthCredentialVerifier verifier = verifiers.get(provider);
        // Use the verifier's canonical providerId (lowercased, stable) as what
        // we persist, so storage isn't polluted by whatever casing the caller
        // supplied. The OpenAPI pattern already forces [a-z0-9-]+ at the edge,
        // but relying on the adapter is the belt-and-braces move.
        String canonicalProvider = verifier.providerId();

        // (2) Verify — outside any transaction.
        VerifiedIdentity identity = verifier.verify(credential);

        // (3) DB work — single transaction.
        UserAndScore persisted = transactionTemplate.execute(status -> {
            User u = userRepository.upsertByProviderSubject(
                    canonicalProvider,
                    identity.providerSubject(),
                    identity.email(),
                    identity.name(),
                    identity.picture());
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
        UserAndScore outcome = Optional.ofNullable(persisted)
                .orElseThrow(() -> new IllegalStateException("Login transaction returned null"));

        // (4) Sign JWT — outside the transaction.
        String sessionToken = sessionService.issue(outcome.user().id());
        return new Result(outcome.user(), outcome.score(), sessionToken);
    }

    /** Internal carrier so the transactional callback can return both values. */
    private record UserAndScore(User user, Score score) {}

    /**
     * Output of a successful login. The session token is the raw JWT — the
     * controller is responsible for putting it into a cookie.
     */
    public record Result(User user, Score score, String sessionToken) {}
}
