package com.tictactoe.backend.testsupport;

import org.flywaydb.core.Flyway;
import org.jooq.DSLContext;
import org.jooq.SQLDialect;
import org.jooq.impl.DSL;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;

/**
 * Hermetic SQLite DB for repository integration tests. One database per test
 * class: each instance writes to its own temp file so parallel classes don't
 * collide, Flyway runs the production migrations against it, and a
 * {@link DSLContext} is exposed for tests to exercise the real jOOQ adapter.
 *
 * <p>We deliberately don't use Testcontainers here — SQLite has no container;
 * it's embedded. This is the cheapest way to get a real engine running against
 * the real migration SQL.
 *
 * <p>Usage:
 * <pre>{@code
 * class MyRepositoryIT {
 *     private static SqliteTestDatabase db;
 *
 *     @BeforeAll static void setup() { db = SqliteTestDatabase.create(); }
 *     @AfterAll  static void tearDown() { db.close(); }
 *     @BeforeEach void resetState() { db.truncateAll(); }
 * }
 * }</pre>
 */
public final class SqliteTestDatabase implements AutoCloseable {

    private final Path dbFile;
    private final DSLContext dsl;

    private SqliteTestDatabase(Path dbFile, DSLContext dsl) {
        this.dbFile = dbFile;
        this.dsl = dsl;
    }

    public static SqliteTestDatabase create() {
        try {
            Path tempDb = Files.createTempFile("tictactoe-test-", ".db");
            // sqlite-jdbc 3.50 does NOT enable FK enforcement by default, so
            // `ON DELETE CASCADE` is a no-op unless we turn it on per-connection.
            // The URL parameter applies to every connection opened on this URL —
            // no per-statement PRAGMA dance needed.
            //
            // Known divergence from production: application.yml uses the same
            // URL format without this flag, so the app currently doesn't enforce
            // FKs either. Worth fixing in the prod datasource URL before any
            // "delete account" flow ships.
            String url = "jdbc:sqlite:" + tempDb.toAbsolutePath() + "?foreign_keys=on";

            // Flyway picks up migrations from the classpath where the production
            // app keeps them — we're asserting on the *real* schema, not a test
            // copy.
            Flyway.configure()
                    .dataSource(url, null, null)
                    .locations("classpath:db/migration")
                    .baselineOnMigrate(false)
                    .load()
                    .migrate();

            // jOOQ needs a connection provider. We let each DSL call open its
            // own JDBC connection — simpler than managing a pool in tests, and
            // SQLite tolerates this fine on a single file.
            DSLContext dsl = DSL.using(url, null, null);
            dsl.configuration().settings().withRenderSchema(false);
            DSLContext scoped = withDialect(dsl);

            // Pin the foreign-keys pragma. sqlite-jdbc has defaulted it ON for
            // a long time, but relying on an upstream default silently is how
            // cascade tests stop catching regressions — assert here so any
            // future driver change fails fast with a clear message instead of
            // making the cascade test a no-op.
            int fkEnabled = scoped.fetchOne("PRAGMA foreign_keys").get(0, Integer.class);
            if (fkEnabled != 1) {
                throw new IllegalStateException(
                        "SQLite FK enforcement is OFF (pragma foreign_keys=" + fkEnabled
                                + "). Repository tests that depend on ON DELETE CASCADE "
                                + "would silently pass without it. Enable it explicitly in the URL.");
            }

            return new SqliteTestDatabase(tempDb, scoped);
        } catch (IOException e) {
            throw new IllegalStateException("Unable to create temp SQLite DB", e);
        }
    }

    private static DSLContext withDialect(DSLContext dsl) {
        // {@link DSL#using(String)} already infers SQLITE from the JDBC URL;
        // deriving with an explicit dialect pins it so a future refactor to a
        // {@code DataSource}-based constructor doesn't silently fall back to
        // {@code SQLDialect.DEFAULT}.
        return DSL.using(dsl.configuration().derive(SQLDialect.SQLITE));
    }

    public DSLContext dsl() {
        return dsl;
    }

    /** Deletes all rows from every app table. Keeps the schema intact. */
    public void truncateAll() {
        // Order matters: scores has an FK to users. Delete children first.
        dsl.deleteFrom(com.tictactoe.backend.jooq.Tables.SCORES).execute();
        dsl.deleteFrom(com.tictactoe.backend.jooq.Tables.USERS).execute();
    }

    @Override
    public void close() {
        // jOOQ's {@code DSL.using(url, ...)} uses a default connection provider
        // that opens and closes a fresh JDBC connection per call — so there's
        // no long-lived handle for us to close here. If this is ever changed
        // to a pooled provider, release it explicitly before deleting files.
        try {
            Files.deleteIfExists(dbFile);
            // SQLite can produce -journal (rollback mode) or -wal/-shm (WAL mode)
            // sibling files depending on driver defaults. Clean them all up so
            // repeated runs don't accumulate temp-file debris.
            String base = dbFile.toString();
            Files.deleteIfExists(Path.of(base + "-journal"));
            Files.deleteIfExists(Path.of(base + "-wal"));
            Files.deleteIfExists(Path.of(base + "-shm"));
        } catch (IOException e) {
            // Best-effort cleanup — don't fail the test suite on tmpdir noise.
        }
    }
}
