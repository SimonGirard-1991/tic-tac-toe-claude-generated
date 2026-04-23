package com.tictactoe.backend.auth;

/**
 * Thrown by {@link OAuthCredentialVerifiers} when the request targets a
 * provider for which no verifier bean is registered. Mapped to HTTP 400 by
 * {@code ApiExceptionHandler} — per the OpenAPI contract, unknown providers
 * are a client error, not a server error.
 */
public class UnknownOAuthProviderException extends RuntimeException {

    private final String provider;

    public UnknownOAuthProviderException(String provider) {
        super("Unknown OAuth provider: " + provider);
        this.provider = provider;
    }

    public String provider() {
        return provider;
    }
}
