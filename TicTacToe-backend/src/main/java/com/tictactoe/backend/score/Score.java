package com.tictactoe.backend.score;

/**
 * A user's cumulative tally. Always non-negative (enforced by DB CHECK
 * constraints in V1__init.sql).
 */
public record Score(int wins, int losses, int draws) {

    public static Score zero() {
        return new Score(0, 0, 0);
    }
}
