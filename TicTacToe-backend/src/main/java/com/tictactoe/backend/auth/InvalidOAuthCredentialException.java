package com.tictactoe.backend.auth;

/**
 * Thrown by an {@link OAuthCredentialVerifier} when the provider rejects the
 * supplied credential (bad signature, expired, wrong audience, malformed,
 * revoked). Mapped to HTTP 401 by {@code ApiExceptionHandler}.
 *
 * <p>Distinct from {@link OAuthVerifierUnavailableException}, which signals
 * an upstream/infrastructure problem (502).
 */
public class InvalidOAuthCredentialException extends RuntimeException {

    private final String provider;

    public InvalidOAuthCredentialException(String provider) {
        super("Invalid OAuth credential for provider " + provider);
        this.provider = provider;
    }

    public String provider() {
        return provider;
    }
}
