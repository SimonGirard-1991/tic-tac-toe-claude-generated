package com.tictactoe.backend.score;

/**
 * Top-N leaderboard row. Lives in the domain package so use cases can return it
 * without leaking a repository-internal type (previously a nested record on
 * {@link ScoreRepository} which the web layer was importing — a layering smell).
 */
public record LeaderboardEntry(String name, String picture, int wins) {}
