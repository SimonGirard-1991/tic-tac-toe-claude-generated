package com.tictactoe.backend.auth;

import com.tictactoe.backend.score.Score;
import com.tictactoe.backend.score.ScoreRepository;
import com.tictactoe.backend.session.SessionService;
import com.tictactoe.backend.user.User;
import com.tictactoe.backend.user.UserRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionStatus;
import org.springframework.transaction.support.SimpleTransactionStatus;

import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * Orchestration tests for {@link LoginWithOAuthProviderUseCase}. The domain
 * itself has no logic worth testing here — all the value is in the ordering
 * guarantees: verify-outside-tx, upsert-inside-tx, score-row bootstrapped,
 * session token issued last.
 *
 * <p>No Spring context: the {@link PlatformTransactionManager} is a mock that
 * returns a no-op status so {@code TransactionTemplate.execute} runs the
 * callback inline. Transactional rollback semantics belong in a DB-integration
 * test (see repository tests), not here — {@code @Transactional} is a no-op
 * without a proxy anyway.
 */
@ExtendWith(MockitoExtension.class)
class LoginWithOAuthProviderUseCaseTest {

    @Mock private OAuthCredentialVerifiers verifiers;
    @Mock private OAuthCredentialVerifier googleVerifier;
    @Mock private UserRepository userRepository;
    @Mock private ScoreRepository scoreRepository;
    @Mock private SessionService sessionService;
    @Mock private PlatformTransactionManager txManager;

    @InjectMocks private LoginWithOAuthProviderUseCase useCase;

    @BeforeEach
    void stubTransactionManager() {
        // Make the transaction manager return a real (no-op) status so
        // TransactionTemplate.execute runs the callback inline. `lenient()`
        // because the failure-path tests (unknown provider, invalid credential,
        // upstream unavailable) throw before the transaction is ever opened —
        // under STRICT_STUBS that would flag this as unnecessary stubbing.
        lenient().when(txManager.getTransaction(any()))
                .thenReturn(new SimpleTransactionStatus());
        // commit / rollback are void — Mockito's default "do nothing" is fine,
        // no explicit stubbing needed.
    }

    @Test
    void execute_verifies_upserts_bootstraps_score_and_issues_session_on_happy_path() {
        // Arrange
        when(verifiers.get("google")).thenReturn(googleVerifier);
        when(googleVerifier.providerId()).thenReturn("google");
        when(googleVerifier.verify("id-token")).thenReturn(new VerifiedIdentity(
                "sub-123", "alice@example.com", "Alice", "https://pic/alice"));

        User persistedUser = new User("user-1", "google", "sub-123",
                "alice@example.com", "Alice", "https://pic/alice");
        when(userRepository.upsertByProviderSubject(
                "google", "sub-123", "alice@example.com", "Alice", "https://pic/alice"))
                .thenReturn(persistedUser);
        when(scoreRepository.findByUserId("user-1"))
                .thenReturn(Optional.of(new Score(3, 2, 1)));
        when(sessionService.issue("user-1")).thenReturn("jwt-for-user-1");

        // Act
        LoginWithOAuthProviderUseCase.Result result = useCase.execute("google", "id-token");

        // Assert
        assertThat(result.user()).isEqualTo(persistedUser);
        assertThat(result.score()).isEqualTo(new Score(3, 2, 1));
        assertThat(result.sessionToken()).isEqualTo("jwt-for-user-1");

        verify(scoreRepository).ensureRowExists("user-1");
        verify(sessionService).issue("user-1");
    }

    @Test
    void execute_persists_under_the_canonical_lowercase_provider_id_not_the_caller_casing() {
        // The caller passes "Google" (mixed case) but the verifier's providerId()
        // is the canonical value — that's what storage must be keyed on.

        // Arrange
        when(verifiers.get("Google")).thenReturn(googleVerifier);
        when(googleVerifier.providerId()).thenReturn("google");
        when(googleVerifier.verify(anyString())).thenReturn(new VerifiedIdentity(
                "sub-42", "bob@example.com", "Bob", null));

        User persisted = new User("u-2", "google", "sub-42",
                "bob@example.com", "Bob", null);
        when(userRepository.upsertByProviderSubject(
                "google", "sub-42", "bob@example.com", "Bob", null))
                .thenReturn(persisted);
        when(scoreRepository.findByUserId("u-2")).thenReturn(Optional.of(Score.zero()));
        when(sessionService.issue("u-2")).thenReturn("jwt");

        // Act
        useCase.execute("Google", "cred");

        // Assert
        ArgumentCaptor<String> providerCaptor = ArgumentCaptor.forClass(String.class);
        verify(userRepository).upsertByProviderSubject(
                providerCaptor.capture(), anyString(), anyString(), anyString(), any());
        assertThat(providerCaptor.getValue()).isEqualTo("google");
    }

    @Test
    void execute_propagates_UnknownOAuthProviderException_without_touching_repositories_or_session() {
        // Arrange
        when(verifiers.get("myspace")).thenThrow(new UnknownOAuthProviderException("myspace"));

        // Act + Assert
        assertThatThrownBy(() -> useCase.execute("myspace", "cred"))
                .isInstanceOf(UnknownOAuthProviderException.class);

        verify(userRepository, never()).upsertByProviderSubject(
                anyString(), anyString(), anyString(), anyString(), any());
        verify(scoreRepository, never()).ensureRowExists(anyString());
        verify(sessionService, never()).issue(anyString());
    }

    @Test
    void execute_propagates_InvalidOAuthCredentialException_without_touching_repositories_or_session() {
        // Arrange
        when(verifiers.get("google")).thenReturn(googleVerifier);
        when(googleVerifier.providerId()).thenReturn("google");
        when(googleVerifier.verify("bad")).thenThrow(new InvalidOAuthCredentialException("google"));

        // Act + Assert
        assertThatThrownBy(() -> useCase.execute("google", "bad"))
                .isInstanceOf(InvalidOAuthCredentialException.class);

        verify(userRepository, never()).upsertByProviderSubject(
                anyString(), anyString(), anyString(), anyString(), any());
        verify(scoreRepository, never()).ensureRowExists(anyString());
        verify(sessionService, never()).issue(anyString());
    }

    @Test
    void execute_propagates_OAuthVerifierUnavailableException_without_touching_repositories_or_session() {
        // Arrange
        when(verifiers.get("google")).thenReturn(googleVerifier);
        when(googleVerifier.providerId()).thenReturn("google");
        when(googleVerifier.verify(anyString())).thenThrow(
                new OAuthVerifierUnavailableException("google", "upstream down", new RuntimeException()));

        // Act + Assert
        assertThatThrownBy(() -> useCase.execute("google", "cred"))
                .isInstanceOf(OAuthVerifierUnavailableException.class);

        verify(userRepository, never()).upsertByProviderSubject(
                anyString(), anyString(), anyString(), anyString(), any());
        verify(sessionService, never()).issue(anyString());
    }

    @Test
    void execute_throws_IllegalStateException_when_score_row_is_missing_after_bootstrap() {
        // Guards the "DB invariant broken" branch — ensureRowExists said OK but
        // the read-back returned empty. We want a loud, distinct failure, not a
        // silent NPE or a misleading business error.

        // Arrange
        when(verifiers.get("google")).thenReturn(googleVerifier);
        when(googleVerifier.providerId()).thenReturn("google");
        when(googleVerifier.verify(anyString())).thenReturn(new VerifiedIdentity(
                "sub-1", "x@example.com", "X", null));
        when(userRepository.upsertByProviderSubject(
                anyString(), anyString(), anyString(), anyString(), any()))
                .thenReturn(new User("u-x", "google", "sub-1",
                        "x@example.com", "X", null));
        when(scoreRepository.findByUserId("u-x")).thenReturn(Optional.empty());

        // Act + Assert
        assertThatThrownBy(() -> useCase.execute("google", "cred"))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("Score row missing")
                .hasMessageContaining("u-x");

        verify(sessionService, never()).issue(anyString());
    }

    /**
     * Pins the transactional-boundary invariant stated in the class javadoc:
     *   verify — outside any tx
     *   upsert + ensureRow + findByUserId — all inside one tx
     *   session issue — outside the tx
     *
     * The javadoc reason is real: the verifier call stalls on cold-cert hits,
     * and with a Hikari pool of 1 (SQLite), holding the connection across that
     * round-trip would serialise every login. A silent refactor that moved the
     * verify inside the tx would reintroduce that stall without any test
     * noticing — so we verify ordering against the TransactionManager itself,
     * not just the call order between collaborators.
     */
    @Test
    void execute_verifies_outside_the_transaction_and_signs_the_session_outside_the_transaction() {
        // Arrange
        var inOrder = org.mockito.Mockito.inOrder(
                googleVerifier, txManager, userRepository,
                scoreRepository, sessionService);

        when(verifiers.get("google")).thenReturn(googleVerifier);
        when(googleVerifier.providerId()).thenReturn("google");
        when(googleVerifier.verify("tok")).thenReturn(new VerifiedIdentity(
                "sub", "e@example.com", "E", null));
        when(userRepository.upsertByProviderSubject(
                anyString(), anyString(), anyString(), anyString(), any()))
                .thenReturn(new User("uid", "google", "sub",
                        "e@example.com", "E", null));
        when(scoreRepository.findByUserId("uid"))
                .thenReturn(Optional.of(Score.zero()));
        when(sessionService.issue("uid")).thenReturn("jwt");

        // Act
        useCase.execute("google", "tok");

        // Assert
        // 1. Verify happens BEFORE any tx is started.
        inOrder.verify(googleVerifier).verify("tok");
        // 2. Tx begins.
        inOrder.verify(txManager).getTransaction(any());
        // 3. All DB work happens inside the tx.
        inOrder.verify(userRepository).upsertByProviderSubject(
                anyString(), anyString(), anyString(), anyString(), any());
        inOrder.verify(scoreRepository).ensureRowExists("uid");
        inOrder.verify(scoreRepository).findByUserId("uid");
        // 4. Tx commits BEFORE the session is signed.
        inOrder.verify(txManager).commit(any(TransactionStatus.class));
        inOrder.verify(sessionService).issue("uid");
    }
}
