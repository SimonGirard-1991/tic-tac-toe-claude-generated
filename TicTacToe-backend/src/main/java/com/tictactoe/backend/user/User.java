package com.tictactoe.backend.user;

/**
 * Immutable user value object — our internal view of a registered user.
 *
 * <p>External identity is the tuple {@code (provider, providerSubject)} as
 * issued by the OAuth/OIDC provider (Google, GitHub, Apple, ...). Internal
 * identity is {@code id} (UUID). Same natural person logging in via two
 * providers yields two distinct rows — account linking, if ever needed, is
 * a separate feature.
 */
public record User(
        String id,
        String provider,
        String providerSubject,
        String email,
        String name,
        String picture
) {}
