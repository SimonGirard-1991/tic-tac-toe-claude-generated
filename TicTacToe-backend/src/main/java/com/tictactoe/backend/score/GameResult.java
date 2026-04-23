package com.tictactoe.backend.score;

/**
 * Domain enum for a single game outcome from the authenticated user's point
 * of view. Kept separate from the OpenAPI-generated enum so the repository /
 * service layer stays free of transport-layer coupling.
 */
public enum GameResult {
    WIN,
    LOSS,
    DRAW
}
