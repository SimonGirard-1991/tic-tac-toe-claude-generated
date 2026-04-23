package com.tictactoe.backend.auth;

/**
 * Thrown by an {@link OAuthCredentialVerifier} when verification could not be
 * performed for infrastructure reasons — provider certs/JWKS unreachable,
 * timeout, etc. Mapped to HTTP 502 by {@code ApiExceptionHandler}.
 *
 * <p>Distinct from {@link InvalidOAuthCredentialException}, which signals a
 * rejected-but-conclusive outcome (401).
 */
public class OAuthVerifierUnavailableException extends RuntimeException {

    private final String provider;

    public OAuthVerifierUnavailableException(String provider, String message, Throwable cause) {
        super(message, cause);
        this.provider = provider;
    }

    public String provider() {
        return provider;
    }
}
