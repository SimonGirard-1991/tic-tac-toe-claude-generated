package com.tictactoe.backend.auth;

/**
 * Provider-agnostic identity extracted from a successfully verified OAuth
 * credential. The {@code providerSubject} is the stable, provider-issued
 * user id (e.g. Google's {@code sub} claim, GitHub's numeric user id).
 *
 * <p>{@code email} and {@code name} are required; see the port's contract.
 */
public record VerifiedIdentity(
        String providerSubject,
        String email,
        String name,
        String picture
) {}
