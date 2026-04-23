package com.tictactoe.backend.auth;

/**
 * Thrown by the login use case when Google's verifier rejects the supplied ID
 * token (bad signature, expired, wrong audience, malformed). Mapped to HTTP 401
 * by {@code ApiExceptionHandler}.
 *
 * <p>Distinct from {@link GoogleTokenVerifier.TokenVerificationException},
 * which signals an upstream/infrastructure problem (502).
 */
public class InvalidGoogleTokenException extends RuntimeException {

    public InvalidGoogleTokenException() {
        super("Invalid Google ID token");
    }
}
