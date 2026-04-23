package com.tictactoe.backend.user;

import com.tictactoe.backend.jooq.tables.records.UsersRecord;
import org.jooq.DSLContext;
import org.springframework.stereotype.Repository;

import java.util.Optional;
import java.util.UUID;

import static com.tictactoe.backend.jooq.Tables.USERS;

/**
 * Users table access. Pure data-access — no transactional boundaries (those
 * live on the use cases) and no cross-aggregate side-effects (initialising the
 * score row is the login use case's job, not this repository's).
 */
@Repository
public class UserRepository {

    private final DSLContext dsl;

    public UserRepository(DSLContext dsl) {
        this.dsl = dsl;
    }

    public User getById(String id) {
        return dsl.selectFrom(USERS)
                .where(USERS.ID.eq(id))
                .fetchOptional()
                .map(UserRepository::toDomain)
                .orElseThrow(() -> new UserAccountMissingException(id));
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
     * on the unique constraint.
     *
     * <p>Returns the post-upsert row — the {@code id} may or may not be the
     * UUID generated here (on conflict the existing id is kept).
     */
    public User upsertByGoogleSub(String googleSub,
                                  String email,
                                  String name,
                                  String picture) {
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

        return findByGoogleSub(googleSub).orElseThrow(() ->
                new IllegalStateException("Upsert for google_sub=" + googleSub
                        + " left no row — DB invariant broken"));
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
