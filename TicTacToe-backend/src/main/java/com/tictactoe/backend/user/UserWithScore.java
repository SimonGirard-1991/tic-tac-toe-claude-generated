package com.tictactoe.backend.user;

import com.tictactoe.backend.score.Score;

/**
 * Domain pair returned by the "fetch current user" use case. Kept as a domain
 * record (not the OpenAPI-generated DTO) so the application layer never depends
 * on the transport schema. Web mapping happens in {@code ApiMappers}.
 */
public record UserWithScore(User user, Score score) {}
