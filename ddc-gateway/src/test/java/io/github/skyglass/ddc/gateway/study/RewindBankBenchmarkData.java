package io.github.skyglass.ddc.gateway.study;

import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.Properties;
import java.util.UUID;

import org.testcontainers.postgresql.PostgreSQLContainer;

import io.github.skyglass.ddc.testsupport.SharedTestDatabase;

/**
 * The DBA fixture of the benchmark: Rewind Bank's accounts, transfers, and card feed in a schema of the benchmark's own
 * on the shared PostgreSQL, and the role {@code bench_bank_app}, which reads and writes them with a password of the run.
 * The DBA loads the rows with {@code generate_series}, so that a full volume loads in seconds, not through a client.
 *
 * @param accounts  the accounts
 * @param transfers the transfers already booked
 * @param password  the password of the role {@code bench_bank_app}
 */
record RewindBankBenchmarkData(int accounts, int transfers, String password) {
    static final String SCHEMA = "bench_bank";
    static final String ROLE = "bench_bank_app";

    /**
     * @param volume {@code full} for Rewind Bank's full volume; anything else for the default volume
     * @return the data of that volume, with a new password
     */
    static RewindBankBenchmarkData of(final String volume) {
        final boolean full = "full".equals(volume);
        return new RewindBankBenchmarkData(full ? 1_000_000 : 10_000, full ? 10_000_000 : 100_000,
                UUID.randomUUID().toString());
    }

    /**
     * Drops what an earlier run left, and creates the schema, its rows, and the role with its grants.
     *
     * @throws SQLException if the database refuses a statement
     */
    void create() throws SQLException {
        drop();
        asDba("CREATE ROLE " + ROLE + " LOGIN PASSWORD '" + this.password + "'",
                "CREATE SCHEMA " + SCHEMA,
                "CREATE TABLE " + SCHEMA + ".account_state (account_id bigint PRIMARY KEY, owner text NOT NULL, "
                        + "balance numeric(14, 2) NOT NULL, opened date NOT NULL)",
                "CREATE TABLE " + SCHEMA + ".transfer (transfer_id bigserial PRIMARY KEY, from_account bigint NOT NULL, "
                        + "to_account bigint NOT NULL, amount numeric(14, 2) NOT NULL, "
                        + "booked_at timestamptz NOT NULL DEFAULT now())",
                "CREATE TABLE " + SCHEMA + ".card_feed (feed_id bigserial PRIMARY KEY, account_id bigint NOT NULL, "
                        + "merchant text NOT NULL, amount numeric(14, 2) NOT NULL, seen_at timestamptz NOT NULL "
                        + "DEFAULT now())",
                "INSERT INTO " + SCHEMA + ".account_state SELECT id, 'owner-' || id, 1000 + id % 500, "
                        + "DATE '2026-01-01' + (id % 300) FROM generate_series(1, " + this.accounts + ") AS id",
                "INSERT INTO " + SCHEMA + ".transfer (from_account, to_account, amount, booked_at) SELECT "
                        + "1 + id % " + this.accounts + ", 1 + (id * 7) % " + this.accounts + ", (id % 9000) / 100.0, "
                        + "TIMESTAMPTZ '2026-01-01 00:00:00+00' + id * INTERVAL '1 second' FROM generate_series(1, "
                        + this.transfers + ") AS id",
                "ANALYZE " + SCHEMA + ".account_state",
                "ANALYZE " + SCHEMA + ".transfer",
                "GRANT USAGE ON SCHEMA " + SCHEMA + " TO " + ROLE,
                "GRANT SELECT, INSERT, UPDATE ON ALL TABLES IN SCHEMA " + SCHEMA + " TO " + ROLE,
                "GRANT USAGE ON ALL SEQUENCES IN SCHEMA " + SCHEMA + " TO " + ROLE);
    }

    /**
     * Drops the schema and the role.
     *
     * @throws SQLException if the database refuses a statement
     */
    void drop() throws SQLException {
        asDba("DROP SCHEMA IF EXISTS " + SCHEMA + " CASCADE", "DO $$ BEGIN IF EXISTS (SELECT FROM pg_roles WHERE "
                + "rolname = '" + ROLE + "') THEN DROP OWNED BY " + ROLE + "; DROP ROLE " + ROLE + "; END IF; END $$");
    }

    /** @return the login of the role {@code bench_bank_app} */
    Properties login() {
        final Properties login = new Properties();
        login.setProperty("user", ROLE);
        login.setProperty("password", this.password);
        return login;
    }

    private static void asDba(final String... statements) throws SQLException {
        final PostgreSQLContainer container = SharedTestDatabase.container();
        try (Connection connection = DriverManager.getConnection(SharedTestDatabase.verifiedJdbcUrl(),
                container.getUsername(), container.getPassword()); Statement statement = connection.createStatement()) {
            for (final String sql : statements) {
                statement.execute(sql);
            }
        }
    }
}
