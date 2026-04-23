package com.tictactoe.backend.user;

/**
 * Immutable user value object — our internal view of a registered user.
 * Derived from a successful Google ID-token verification, keyed internally
 * by {@code id} (UUID) and externally by {@code googleSub}.
 */
public record User(
        String id,
        String googleSub,
        String email,
        String name,
        String picture
) {}
