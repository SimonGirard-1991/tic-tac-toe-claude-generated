package com.tictactoe.backend.auth.google;

import com.google.api.client.googleapis.auth.oauth2.GoogleIdToken;
import com.google.api.client.googleapis.auth.oauth2.GoogleIdTokenVerifier;
import com.google.api.client.googleapis.auth.oauth2.GooglePublicKeysManager;
import com.google.api.client.http.javanet.NetHttpTransport;
import com.google.api.client.json.gson.GsonFactory;
import com.tictactoe.backend.auth.InvalidOAuthCredentialException;
import com.tictactoe.backend.auth.OAuthCredentialVerifier;
import com.tictactoe.backend.auth.OAuthVerifierUnavailableException;
import com.tictactoe.backend.auth.VerifiedIdentity;
import com.tictactoe.backend.config.AppProperties;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

import java.io.IOException;
import java.security.GeneralSecurityException;
import java.util.Collections;
import java.util.Optional;

/**
 * Adapter: implements the provider-agnostic {@link OAuthCredentialVerifier}
 * port for Google OIDC ID tokens. All Google-specific types and config live
 * here; no other module imports {@code com.google.*}.
 *
 * <p>Adding another provider = a sibling class in another package implementing
 * the same port. Nothing in this class needs to be touched.
 *
 * <p><strong>Why we pre-warm the public-keys manager at construction:</strong>
 * {@link GoogleIdTokenVerifier} fetches Google's signing certs the first time
 * any token is verified, and caches them for their {@code max-age} (hours).
 * Without pre-warming, the <em>first</em> user login pays the full
 * cert-fetch latency inside the request path. With our SQLite pool of 1
 * that first cold fetch would head-of-line block every other request
 * until it returned. Warming in the constructor shifts that cost to startup,
 * where it's harmless — and leaves the steady-state request path
 * cache-only.
 *
 * <p>The Google client builders don't expose an HTTP timeout hook and
 * {@link NetHttpTransport} is final, so timeouts at the transport level
 * aren't cleanly configurable. Pre-warming is the real fix anyway: steady
 * state has zero outbound HTTP from the request path.
 */
@Component
public class GoogleOAuthCredentialVerifier implements OAuthCredentialVerifier {

    public static final String PROVIDER_ID = "google";

    private static final Logger log = LoggerFactory.getLogger(GoogleOAuthCredentialVerifier.class);

    private final GoogleIdTokenVerifier verifier;

    public GoogleOAuthCredentialVerifier(AppProperties appProperties) {
        GooglePublicKeysManager keysManager = new GooglePublicKeysManager.Builder(
                new NetHttpTransport(),
                GsonFactory.getDefaultInstance())
                .build();

        // Pre-warm at startup. Don't hard-fail the app if Google is momentarily
        // unreachable during boot — the first user login will lazily retry.
        // Log at WARN so an on-call engineer can correlate a slow-first-login
        // with a boot-time fetch failure.
        try {
            keysManager.refresh();
        } catch (GeneralSecurityException | IOException e) {
            log.warn("Failed to pre-warm Google public keys at startup; "
                    + "first login will retry the fetch", e);
        }

        this.verifier = new GoogleIdTokenVerifier.Builder(keysManager)
                .setAudience(Collections.singletonList(
                        appProperties.oauth().google().clientId()))
                .build();
    }

    @Override
    public String providerId() {
        return PROVIDER_ID;
    }

    @Override
    public VerifiedIdentity verify(String credential) {
        GoogleIdToken token;
        try {
            token = verifier.verify(credential);
        } catch (IllegalArgumentException e) {
            // Malformed JWT (not parseable, bad base64, not three segments) —
            // same outcome as a failed signature check: the credential is bad.
            throw new InvalidOAuthCredentialException(PROVIDER_ID);
        } catch (GeneralSecurityException | IOException e) {
            // Certs/JWKS unreachable, timeout, etc. Distinct from "this token
            // is invalid" so callers map to 502 rather than 401.
            throw new OAuthVerifierUnavailableException(PROVIDER_ID,
                    "Unable to verify Google ID token", e);
        }
        if (token == null) {
            // verifier.verify returns null on audience/signature mismatch.
            throw new InvalidOAuthCredentialException(PROVIDER_ID);
        }
        GoogleIdToken.Payload payload = token.getPayload();
        String email = payload.getEmail();
        String name = Optional.ofNullable((String) payload.get("name")).orElse(email);
        String picture = (String) payload.get("picture");
        return new VerifiedIdentity(payload.getSubject(), email, name, picture);
    }
}
