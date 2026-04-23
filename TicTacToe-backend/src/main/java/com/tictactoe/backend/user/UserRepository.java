package com.tictactoe.backend.user;

import com.tictactoe.backend.jooq.tables.records.UsersRecord;
import org.jooq.DSLContext;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;

import java.util.Optional;
import java.util.UUID;

import static com.tictactoe.backend.jooq.Tables.SCORES;
import static com.tictactoe.backend.jooq.Tables.USERS;

/**
 * Users table access. Keeps SQL narrow and intention-revealing — no
 * {@code save(Entity)} catch-alls.
 */
@Repository
public class UserRepository {

    private final DSLContext dsl;

    public UserRepository(DSLContext dsl) {
        this.dsl = dsl;
    }

    public Optional<User> findById(String id) {
        return dsl.selectFrom(USERS)
                .where(USERS.ID.eq(id))
                .fetchOptional()
                .map(UserRepository::toDomain);
    }

    public Optional<User> findByGoogleSub(String googleSub) {
        return dsl.selectFrom(USERS)
                .where(USERS.GOOGLE_SUB.eq(googleSub))
                .fetchOptional()
                .map(UserRepository::toDomain);
    }

    /**
     * Upsert by {@code google_sub} using a single {@code ON CONFLICT} statement
     * so concurrent first-time logins for the same Google account don't race
     * on the unique constraint. Also ensures the matching {@code scores} row
     * exists (likewise via {@code ON CONFLICT}), so downstream /me and
     * /scores/result calls never NPE-guard on a missing score row.
     */
    @Transactional
    public User upsertByGoogleSub(String googleSub,
                                  String email,
                                  String name,
                                  String picture) {
        // SQLite's ON CONFLICT (google_sub) DO UPDATE is idempotent under
        // concurrent inserts. We generate a fresh UUID for the INSERT path;
        // on conflict, the existing id is kept (we don't touch USERS.ID).
        String newId = UUID.randomUUID().toString();
        dsl.insertInto(USERS)
                .set(USERS.ID, newId)
                .set(USERS.GOOGLE_SUB, googleSub)
                .set(USERS.EMAIL, email)
                .set(USERS.NAME, name)
                .set(USERS.PICTURE, picture)
                .onConflict(USERS.GOOGLE_SUB)
                .doUpdate()
                .set(USERS.EMAIL, email)
                .set(USERS.NAME, name)
                .set(USERS.PICTURE, picture)
                .execute();

        // Read back after upsert — this is the authoritative id (may or may
        // not be the newId we just generated).
        User user = findByGoogleSub(googleSub).orElseThrow(() ->
                new IllegalStateException("Upsert for google_sub=" + googleSub
                        + " left no row — DB invariant broken"));

        // Idempotent score-row init: safe under races with a concurrent
        // first-login for the same user.
        dsl.insertInto(SCORES)
                .set(SCORES.USER_ID, user.id())
                .set(SCORES.WINS, 0)
                .set(SCORES.LOSSES, 0)
                .set(SCORES.DRAWS, 0)
                .onConflictDoNothing()
                .execute();

        return user;
    }

    private static User toDomain(UsersRecord r) {
        return new User(
                r.getId(),
                r.getGoogleSub(),
                r.getEmail(),
                r.getName(),
                r.getPicture()
        );
    }
}
