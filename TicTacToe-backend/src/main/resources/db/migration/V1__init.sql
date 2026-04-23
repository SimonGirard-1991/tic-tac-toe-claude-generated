-- Tic Tac Toe — initial schema
--
-- Notes:
--   * VARCHAR is used (not TEXT) so that jOOQ's DDLDatabase (which parses the
--     schema through an embedded H2) is happy indexing these columns. SQLite
--     treats VARCHAR as TEXT-affinity at runtime, so there's no behavioural
--     difference vs. TEXT.
--   * created_at is stored as ISO-8601 text; SQLite computes the default via
--     strftime() at INSERT time. (jOOQ's codegen drops the expression default,
--     which is fine — only the runtime DB cares about it.)
--   * scores.user_id is both PK and FK — a user has exactly one score row.

CREATE TABLE users (
    id           VARCHAR(36)  NOT NULL PRIMARY KEY,
    google_sub   VARCHAR(64)  NOT NULL UNIQUE,
    email        VARCHAR(320) NOT NULL,
    name         VARCHAR(200) NOT NULL,
    picture      VARCHAR(2048),
    created_at   VARCHAR(40)  NOT NULL DEFAULT (strftime('%Y-%m-%dT%H:%M:%fZ', 'now'))
);

CREATE INDEX idx_users_email ON users(email);

CREATE TABLE scores (
    user_id   VARCHAR(36) NOT NULL PRIMARY KEY,
    wins      INTEGER     NOT NULL DEFAULT 0 CHECK (wins   >= 0),
    losses    INTEGER     NOT NULL DEFAULT 0 CHECK (losses >= 0),
    draws     INTEGER     NOT NULL DEFAULT 0 CHECK (draws  >= 0),
    FOREIGN KEY (user_id) REFERENCES users(id) ON DELETE CASCADE
);

CREATE INDEX idx_scores_wins ON scores(wins);
