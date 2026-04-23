package com.tictactoe.backend.web;

import com.tictactoe.backend.api.model.LeaderboardEntry;
import com.tictactoe.backend.api.model.ResultRequest;
import com.tictactoe.backend.api.model.Score;
import com.tictactoe.backend.api.model.User;
import com.tictactoe.backend.api.model.UserWithScore;
import com.tictactoe.backend.score.GameResult;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.net.URI;
import java.net.URISyntaxException;

/**
 * Static factory methods between domain types and OpenAPI-generated DTOs.
 *
 * <p>Kept in one place so the two naming collisions ({@code User}, {@code Score}
 * both exist as domain records <em>and</em> generated DTOs) don't leak into
 * every controller.
 */
final class ApiMappers {

    private static final Logger log = LoggerFactory.getLogger(ApiMappers.class);

    private ApiMappers() {}

    static UserWithScore toUserWithScore(com.tictactoe.backend.user.User domainUser,
                                         com.tictactoe.backend.score.Score domainScore) {
        return new UserWithScore(toUser(domainUser), toScore(domainScore));
    }

    static User toUser(com.tictactoe.backend.user.User domainUser) {
        User apiUser = new User(domainUser.id(), domainUser.email(), domainUser.name());
        apiUser.setPicture(toUri(domainUser.picture()));
        return apiUser;
    }

    static Score toScore(com.tictactoe.backend.score.Score domainScore) {
        return new Score(domainScore.wins(), domainScore.losses(), domainScore.draws());
    }

    static LeaderboardEntry toLeaderboardEntry(com.tictactoe.backend.score.LeaderboardEntry e) {
        LeaderboardEntry dto = new LeaderboardEntry(e.name(), e.wins());
        dto.setPicture(toUri(e.picture()));
        return dto;
    }

    /**
     * API enum → domain enum. Kept here so the controller doesn't carry a
     * tiny private switch.
     */
    static GameResult toDomain(ResultRequest.ResultEnum apiEnum) {
        return switch (apiEnum) {
            case WIN  -> GameResult.WIN;
            case LOSS -> GameResult.LOSS;
            case DRAW -> GameResult.DRAW;
        };
    }

    /**
     * The OpenAPI contract types {@code picture} as {@code format: uri}, so the
     * generator emits {@link URI}. The DB stores the raw string from Google. If
     * it's not a parseable URI we drop it rather than fail the whole response.
     */
    private static URI toUri(String raw) {
        if (raw == null || raw.isBlank()) return null;
        try {
            return new URI(raw);
        } catch (URISyntaxException e) {
            // Google occasionally returns URLs with unencoded characters. Drop
            // rather than fail the whole response, but log so a recurring
            // pattern is visible. (Log the prefix only — the full URL can act
            // as a weak tracking identifier.)
            log.debug("Dropping unparseable picture URI (prefix={})",
                    raw.substring(0, Math.min(16, raw.length())));
            return null;
        }
    }
}
