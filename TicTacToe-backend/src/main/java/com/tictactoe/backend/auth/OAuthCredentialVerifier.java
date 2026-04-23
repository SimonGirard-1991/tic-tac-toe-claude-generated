package com.tictactoe.backend.auth;

/**
 * Port for verifying an OAuth/OIDC credential issued by a specific provider.
 *
 * <p><strong>Add a new provider</strong> by implementing this interface as a
 * Spring {@code @Component} and returning a distinct {@link #providerId()}.
 * No other code — controller, use case, registry, DB schema — needs to change.
 *
 * <p>Exception contract:
 * <ul>
 *   <li>Throw {@link InvalidOAuthCredentialException} when the provider
 *       rejects the credential (bad signature, expired, wrong audience,
 *       malformed, revoked). Mapped to HTTP 401.</li>
 *   <li>Throw {@link OAuthVerifierUnavailableException} when verification
 *       could not be performed (upstream unreachable, timeout, etc.). Mapped
 *       to HTTP 502.</li>
 * </ul>
 *
 * <p>Implementations must return a fully-populated {@link VerifiedIdentity} —
 * in particular, {@code email} and {@code name} must be non-null. If a
 * provider does not deliver them as part of credential verification, the
 * implementation is responsible for fetching them (e.g. GitHub's user API)
 * before returning, or for failing verification.
 */
public interface OAuthCredentialVerifier {

    /**
     * Stable, lowercase identifier for this provider. Matches the
     * {@code {provider}} path parameter of {@code POST /auth/oauth/{provider}}.
     * Must match {@code ^[a-z0-9-]+$}.
     */
    String providerId();

    /**
     * @throws InvalidOAuthCredentialException   if the credential is rejected
     * @throws OAuthVerifierUnavailableException if verification could not be performed
     */
    VerifiedIdentity verify(String credential);
}
