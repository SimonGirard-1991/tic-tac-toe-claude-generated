package com.tictactoe.backend.auth;

import com.google.api.client.googleapis.auth.oauth2.GoogleIdToken;
import com.google.api.client.googleapis.auth.oauth2.GoogleIdTokenVerifier;
import com.google.api.client.http.javanet.NetHttpTransport;
import com.google.api.client.json.gson.GsonFactory;
import com.tictactoe.backend.config.AppProperties;
import org.springframework.stereotype.Component;

import java.security.GeneralSecurityException;
import java.util.Collections;
import java.util.Optional;

/**
 * Thin wrapper around Google's {@link GoogleIdTokenVerifier}. Hides the
 * client-library construction and returns an {@link Optional} to make the
 * "valid token / not a valid token" outcome explicit at the call site.
 *
 * <p>Any IO problem (Google certs unreachable) surfaces as a checked
 * {@link GeneralSecurityException} / IO exception, wrapped as an unchecked
 * {@link TokenVerificationException} so callers can translate to 401/500.
 */
@Component
public class GoogleTokenVerifier {

    private final GoogleIdTokenVerifier verifier;

    public GoogleTokenVerifier(AppProperties appProperties) {
        this.verifier = new GoogleIdTokenVerifier.Builder(
                new NetHttpTransport(),
                GsonFactory.getDefaultInstance())
                .setAudience(Collections.singletonList(appProperties.google().clientId()))
                .build();
    }

    /**
     * @return the verified token payload, or empty if the token was not issued
     *         for our client ID or is otherwise invalid (expired, bad signature).
     * @throws TokenVerificationException when verification could not be performed
     *         (e.g. Google's certs are unreachable).
     */
    public Optional<GoogleIdToken.Payload> verify(String idToken) {
        try {
            GoogleIdToken token = verifier.verify(idToken);
            return Optional.ofNullable(token).map(GoogleIdToken::getPayload);
        } catch (IllegalArgumentException e) {
            // Malformed JWT (not parseable, bad base64, not three segments). Treat
            // the same as a failed signature check — i.e. "not a valid token".
            return Optional.empty();
        } catch (GeneralSecurityException | java.io.IOException e) {
            // Infrastructure problem — certs unreachable, etc. Distinct from a
            // "this token is invalid" outcome, so callers can map it to 502
            // rather than 401.
            throw new TokenVerificationException("Unable to verify Google ID token", e);
        }
    }

    public static final class TokenVerificationException extends RuntimeException {
        public TokenVerificationException(String message, Throwable cause) {
            super(message, cause);
        }
    }
}
