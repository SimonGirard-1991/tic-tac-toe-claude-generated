package com.tictactoe.backend.web;

import com.tictactoe.backend.api.model.LeaderboardEntryDTO;
import com.tictactoe.backend.api.model.ResultRequestDTO;
import com.tictactoe.backend.api.model.ScoreDTO;
import com.tictactoe.backend.api.model.UserDTO;
import com.tictactoe.backend.api.model.UserWithScoreDTO;
import com.tictactoe.backend.score.GameResult;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.net.URI;
import java.net.URISyntaxException;

/**
 * Static factory methods between domain types and OpenAPI-generated DTOs.
 *
 * <p>DTOs carry the {@code DTO} suffix (configured via
 * {@code modelNameSuffix} in build.gradle.kts) so transport types never
 * collide with their domain counterparts ({@code User}, {@code Score},
 * {@code UserWithScore}, {@code LeaderboardEntry}).
 */
final class ApiMappers {

    private static final Logger log = LoggerFactory.getLogger(ApiMappers.class);

    private ApiMappers() {}

    static UserWithScoreDTO toUserWithScore(com.tictactoe.backend.user.User domainUser,
                                            com.tictactoe.backend.score.Score domainScore) {
        return new UserWithScoreDTO(toUser(domainUser), toScore(domainScore));
    }

    static UserDTO toUser(com.tictactoe.backend.user.User domainUser) {
        UserDTO dto = new UserDTO(domainUser.id(), domainUser.email(), domainUser.name());
        dto.setPicture(toUri(domainUser.picture()));
        return dto;
    }

    static ScoreDTO toScore(com.tictactoe.backend.score.Score domainScore) {
        return new ScoreDTO(domainScore.wins(), domainScore.losses(), domainScore.draws());
    }

    static LeaderboardEntryDTO toLeaderboardEntry(com.tictactoe.backend.score.LeaderboardEntry e) {
        LeaderboardEntryDTO dto = new LeaderboardEntryDTO(e.name(), e.wins());
        dto.setPicture(toUri(e.picture()));
        return dto;
    }

    /**
     * API enum → domain enum. Kept here so the controller doesn't carry a
     * tiny private switch.
     */
    static GameResult toDomain(ResultRequestDTO.ResultEnum apiEnum) {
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
