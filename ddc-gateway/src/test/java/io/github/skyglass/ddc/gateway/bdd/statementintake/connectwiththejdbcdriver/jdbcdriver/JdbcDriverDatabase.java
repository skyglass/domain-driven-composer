package io.github.skyglass.ddc.gateway.bdd.statementintake.connectwiththejdbcdriver.jdbcdriver;

import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.SQLException;
import java.util.Map;
import java.util.Properties;
import java.util.UUID;


import io.github.skyglass.ddc.testsupport.DatabaseCollisions;
import io.github.skyglass.ddc.testsupport.SharedTestDatabase;

/**
 * The DBA fixture of the JDBC driver's scenarios on the shared PostgreSQL: Rewind Bank's {@code account_state} in a
 * schema of the scenarios' own, the analyst's role, which may read it, and the role of {@code bank-app}, which may
 * write it, each with a password of the scenario. The names are the scenarios' own, so that no other test JVM's
 * fixture meets them.
 */
final class JdbcDriverDatabase {
    static final String SCHEMA = "jdbc_driver_bank";
    static final String TABLE = SCHEMA + ".account_state";
    static final String ANALYST = "driver_analyst";
    static final String BANK_APP = "driver_bank_app";
    private final String password = UUID.randomUUID().toString();

    String password() {
        return this.password;
    }

    /**
     * Creates both roles, the schema, the table with three accounts, and the grants, by the user guide's database
     * setup; the table is the scenarios' own migration, run by the DBA.
     */
    // [itest -> dsn~dba-provides-identities~1]
    void create() {
        drop();
        try {
            SharedTestDatabase.applySetup("client-login-with-password", Map.of("ROLE", ANALYST, "PASSWORD",
                    this.password));
            SharedTestDatabase.applySetup("client-login-with-password", Map.of("ROLE", BANK_APP, "PASSWORD",
                    this.password));
            SharedTestDatabase.applySetup("client-schema", Map.of("SCHEMA", SCHEMA));
            try (Connection connection = SharedTestDatabase.asDba()) {
                DatabaseCollisions.execute(connection, "CREATE TABLE " + TABLE + " (account_id text PRIMARY KEY, "
                        + "owner text NOT NULL, balance numeric(12, 2) NOT NULL, opened date NOT NULL, flagged boolean "
                        + "NOT NULL DEFAULT false)",
                        "INSERT INTO " + TABLE + " VALUES ('A-1', 'Anna', 250.00, DATE '2026-12-01', false), "
                                + "('A-2', 'Ben', 75.50, DATE '2026-12-02', true), ('A-3', 'Chloe', 0.00, "
                                + "DATE '2026-12-03', false)");
            }
            SharedTestDatabase.applySetup("client-reads", Map.of("SCHEMA", SCHEMA, "ROLE", ANALYST));
            SharedTestDatabase.applySetup("client-writes", Map.of("SCHEMA", SCHEMA, "ROLE", BANK_APP));
            SharedTestDatabase.applySetup("client-temporary-tables", Map.of("ROLE", BANK_APP));
        } catch (final SQLException exception) {
            throw new IllegalStateException(exception);
        }
    }

    /** Drops the schema and both roles. */
    void drop() {
        try {
            SharedTestDatabase.dropSchemas(SCHEMA);
        } catch (final SQLException exception) {
            throw new IllegalStateException(exception);
        }
        asTheDba(dropRole(ANALYST), dropRole(BANK_APP));
    }

    private static String dropRole(final String role) {
        return "DO $$ BEGIN IF EXISTS (SELECT FROM pg_roles WHERE rolname = '" + role + "') THEN DROP OWNED BY " + role
                + "; DROP ROLE " + role + "; END IF; END $$";
    }

    /**
     * @param role a role of the fixture
     * @return its connection directly to the shared PostgreSQL, through PostgreSQL's own driver
     * @throws SQLException if the database refuses the login
     */
    Connection directly(final String role) throws SQLException {
        return DriverManager.getConnection(SharedTestDatabase.verifiedJdbcUrl(), login(role));
    }

    /**
     * @param role a role of the fixture
     * @return the user and password of its login
     */
    Properties login(final String role) {
        final Properties login = new Properties();
        login.setProperty("user", role);
        login.setProperty("password", this.password);
        return login;
    }

    /**
     * @param sql a query of one number
     * @return its answer, read as the DBA
     */
    long countAsDba(final String sql) {
        try (Connection connection = SharedTestDatabase.asDba(); var statement = connection.createStatement();
                var rows = statement.executeQuery(sql)) {
            rows.next();
            return rows.getLong(1);
        } catch (final SQLException exception) {
            throw new IllegalStateException(exception);
        }
    }

    /**
     * @param sql a query of one text
     * @return its answer, read as the DBA, or {@code null} when there is no row
     */
    String textAsDba(final String sql) {
        try (Connection connection = SharedTestDatabase.asDba(); var statement = connection.createStatement();
                var rows = statement.executeQuery(sql)) {
            return rows.next() ? rows.getString(1) : null;
        } catch (final SQLException exception) {
            throw new IllegalStateException(exception);
        }
    }

    private static void asTheDba(final String... statements) {
        try (Connection connection = SharedTestDatabase.asDba()) {
            DatabaseCollisions.execute(connection, statements);
        } catch (final SQLException exception) {
            throw new IllegalStateException(exception);
        }
    }

}
