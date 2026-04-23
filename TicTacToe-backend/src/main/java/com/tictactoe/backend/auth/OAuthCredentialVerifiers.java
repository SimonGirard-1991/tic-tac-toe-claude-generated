package com.tictactoe.backend.auth;

import org.springframework.stereotype.Component;

import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * Registry of {@link OAuthCredentialVerifier} beans, keyed by
 * (lowercased) {@code providerId()}.
 *
 * <p>Spring injects every {@code OAuthCredentialVerifier} bean on the
 * classpath; adding a provider is therefore purely additive — no edits to
 * this class. Duplicate provider ids fail fast at startup (misconfiguration,
 * surface early rather than have silently-shadowed adapters in prod).
 */
@Component
public class OAuthCredentialVerifiers {

    private final Map<String, OAuthCredentialVerifier> byProvider;

    public OAuthCredentialVerifiers(List<OAuthCredentialVerifier> verifiers) {
        this.byProvider = verifiers.stream().collect(Collectors.toUnmodifiableMap(
                v -> normalize(v.providerId()),
                Function.identity(),
                (a, b) -> {
                    throw new IllegalStateException(
                            "Duplicate OAuthCredentialVerifier for providerId='"
                                    + a.providerId() + "' ("
                                    + a.getClass().getName() + " and "
                                    + b.getClass().getName() + ")");
                }
        ));
    }

    /**
     * @throws UnknownOAuthProviderException if no verifier is registered for
     *         the requested provider. Mapped to HTTP 400.
     */
    public OAuthCredentialVerifier get(String providerId) {
        OAuthCredentialVerifier verifier = byProvider.get(normalize(providerId));
        if (verifier == null) {
            throw new UnknownOAuthProviderException(providerId);
        }
        return verifier;
    }

    private static String normalize(String s) {
        return s == null ? "" : s.toLowerCase(Locale.ROOT);
    }
}
