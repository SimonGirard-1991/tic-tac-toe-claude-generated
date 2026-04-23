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
 *
 * <p>External identity is the tuple {@code (provider, provider_subject)}.
 * Upsert is keyed on that tuple so concurrent first-time logins for the same
 * provider account don't race on the unique constraint.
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

    public Optional<User> findByProviderSubject(String provider, String providerSubject) {
        return dsl.selectFrom(USERS)
                .where(USERS.PROVIDER.eq(provider))
                .and(USERS.PROVIDER_SUBJECT.eq(providerSubject))
                .fetchOptional()
                .map(UserRepository::toDomain);
    }

    /**
     * Upsert by {@code (provider, provider_subject)} using a single
     * {@code ON CONFLICT} statement so concurrent first-time logins for the
     * same provider account don't race on the unique constraint.
     *
     * <p>Returns the post-upsert row — the {@code id} may or may not be the
     * UUID generated here (on conflict the existing id is kept).
     */
    public User upsertByProviderSubject(String provider,
                                        String providerSubject,
                                        String email,
                                        String name,
                                        String picture) {
        String newId = UUID.randomUUID().toString();
        dsl.insertInto(USERS)
                .set(USERS.ID, newId)
                .set(USERS.PROVIDER, provider)
                .set(USERS.PROVIDER_SUBJECT, providerSubject)
                .set(USERS.EMAIL, email)
                .set(USERS.NAME, name)
                .set(USERS.PICTURE, picture)
                .onConflict(USERS.PROVIDER, USERS.PROVIDER_SUBJECT)
                .doUpdate()
                .set(USERS.EMAIL, email)
                .set(USERS.NAME, name)
                .set(USERS.PICTURE, picture)
                .execute();

        return findByProviderSubject(provider, providerSubject).orElseThrow(() ->
                new IllegalStateException("Upsert for provider=" + provider
                        + " subject=" + providerSubject
                        + " left no row — DB invariant broken"));
    }

    private static User toDomain(UsersRecord r) {
        return new User(
                r.getId(),
                r.getProvider(),
                r.getProviderSubject(),
                r.getEmail(),
                r.getName(),
                r.getPicture()
        );
    }
}
