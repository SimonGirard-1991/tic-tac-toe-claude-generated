package com.tictactoe.backend.score;

import com.tictactoe.backend.jooq.tables.records.ScoresRecord;
import com.tictactoe.backend.user.UserAccountMissingException;
import org.jooq.DSLContext;
import org.jooq.UpdateSetFirstStep;
import org.jooq.UpdateSetMoreStep;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

import static com.tictactoe.backend.jooq.Tables.SCORES;
import static com.tictactoe.backend.jooq.Tables.USERS;

/**
 * Scores table access. Pure data-access — no HTTP semantics, no transactional
 * boundaries (those live on the use cases). Returns {@link Optional} where
 * absence is a legitimate branch the caller must decide how to map; throws
 * {@link UserAccountMissingException} where absence means the account is gone.
 */
@Repository
public class ScoreRepository {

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
     * Idempotent score-row initialisation for a freshly-seen user. Safe under
     * concurrent first-login races for the same user.
     */
    public void ensureRowExists(String userId) {
        dsl.insertInto(SCORES)
                .set(SCORES.USER_ID, userId)
                .set(SCORES.WINS, 0)
                .set(SCORES.LOSSES, 0)
                .set(SCORES.DRAWS, 0)
                .onConflictDoNothing()
                .execute();
    }

    public Score incrementResult(String userId, GameResult result) {
        UpdateSetFirstStep<ScoresRecord> update = dsl.update(SCORES);
        UpdateSetMoreStep<ScoresRecord> step = switch (result) {
            case WIN  -> update.set(SCORES.WINS,   SCORES.WINS.plus(1));
            case LOSS -> update.set(SCORES.LOSSES, SCORES.LOSSES.plus(1));
            case DRAW -> update.set(SCORES.DRAWS,  SCORES.DRAWS.plus(1));
        };
        int rows = step.where(SCORES.USER_ID.eq(userId)).execute();
        if (rows == 0) {
            throw new UserAccountMissingException(userId);
        }
        return findByUserId(userId)
                .orElseThrow(() -> new UserAccountMissingException(userId));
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
}
