package com.tictactoe.backend.score;

import com.tictactoe.backend.jooq.tables.records.ScoresRecord;
import org.jooq.DSLContext;
import org.jooq.UpdateSetFirstStep;
import org.jooq.UpdateSetMoreStep;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.util.List;
import java.util.Optional;

import static com.tictactoe.backend.jooq.Tables.SCORES;
import static com.tictactoe.backend.jooq.Tables.USERS;

@Repository
public class ScoreRepository {

    private static final Logger log = LoggerFactory.getLogger(ScoreRepository.class);

    private static final int LEADERBOARD_SIZE = 10;

    private final DSLContext dsl;

    public ScoreRepository(DSLContext dsl) {
        this.dsl = dsl;
    }

    public Optional<Score> findByUserId(String userId) {
        return dsl.selectFrom(SCORES)
                .where(SCORES.USER_ID.eq(userId))
                .fetchOptional()
                .map(ScoreRepository::toDomain);
    }

    /**
     * Atomically bumps the correct counter for the given result and returns
     * the new tally. Single-statement UPDATE — no read-modify-write race.
     * 401s if the user's score row is missing (e.g. the account was deleted
     * between the session being minted and the request landing).
     */
    @Transactional
    public Score incrementResult(String userId, GameResult result) {
        UpdateSetFirstStep<ScoresRecord> update = dsl.update(SCORES);
        UpdateSetMoreStep<ScoresRecord> step = switch (result) {
            case WIN  -> update.set(SCORES.WINS,   SCORES.WINS.plus(1));
            case LOSS -> update.set(SCORES.LOSSES, SCORES.LOSSES.plus(1));
            case DRAW -> update.set(SCORES.DRAWS,  SCORES.DRAWS.plus(1));
        };
        int rows = step.where(SCORES.USER_ID.eq(userId)).execute();

        if (rows == 0) {
            // Only path here: the user was deleted after authentication. The
            // scaffold has no delete endpoint, so this would surface a bug —
            // WARN rather than swallow, so an on-call engineer can correlate
            // the 401 with whatever removed the row.
            log.warn("incrementResult affected 0 rows — scores row missing for userId={}", userId);
            throw new ResponseStatusException(
                    HttpStatus.UNAUTHORIZED, "User no longer exists");
        }

        return findByUserId(userId).orElseThrow(() ->
                new IllegalStateException(
                        "Score row vanished for user " + userId
                                + " between UPDATE and SELECT — DB invariant broken"));
    }

    public List<LeaderboardEntry> topByWins() {
        return dsl.select(USERS.NAME, USERS.PICTURE, SCORES.WINS)
                .from(SCORES)
                .join(USERS).on(USERS.ID.eq(SCORES.USER_ID))
                .orderBy(SCORES.WINS.desc(), USERS.NAME.asc())
                .limit(LEADERBOARD_SIZE)
                .fetch(r -> new LeaderboardEntry(
                        r.get(USERS.NAME),
                        r.get(USERS.PICTURE),
                        r.get(SCORES.WINS)
                ));
    }

    private static Score toDomain(ScoresRecord r) {
        return new Score(r.getWins(), r.getLosses(), r.getDraws());
    }

    public record LeaderboardEntry(String name, String picture, int wins) {}
}
