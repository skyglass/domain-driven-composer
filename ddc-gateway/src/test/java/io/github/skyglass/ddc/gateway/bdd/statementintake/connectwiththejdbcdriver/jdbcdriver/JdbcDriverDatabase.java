package io.github.skyglass.ddc.gateway.bdd.statementintake.connectwiththejdbcdriver.jdbcdriver;

import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.SQLException;
import java.util.Properties;
import java.util.UUID;

import org.testcontainers.postgresql.PostgreSQLContainer;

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

    /** Creates the schema, the table with three accounts, and both roles with their grants. */
    void create() {
        drop();
        asDba("CREATE ROLE " + ANALYST + " LOGIN PASSWORD '" + this.password + "'",
                "CREATE ROLE " + BANK_APP + " LOGIN PASSWORD '" + this.password + "'",
                "CREATE SCHEMA " + SCHEMA,
                "CREATE TABLE " + TABLE + " (account_id text PRIMARY KEY, owner text NOT NULL, balance numeric(12, 2)"
                        + " NOT NULL, opened date NOT NULL, flagged boolean NOT NULL DEFAULT false)",
                "INSERT INTO " + TABLE + " VALUES ('A-1', 'Anna', 250.00, DATE '2026-12-01', false), "
                        + "('A-2', 'Ben', 75.50, DATE '2026-12-02', true), ('A-3', 'Chloe', 0.00, DATE '2026-12-03', "
                        + "false)",
                "GRANT USAGE ON SCHEMA " + SCHEMA + " TO " + ANALYST + ", " + BANK_APP,
                "GRANT SELECT ON " + TABLE + " TO " + ANALYST,
                "GRANT SELECT, INSERT, UPDATE, DELETE ON " + TABLE + " TO " + BANK_APP,
                "GRANT TEMPORARY ON DATABASE " + SharedTestDatabase.container().getDatabaseName() + " TO " + BANK_APP);
    }

    /** Drops the schema and both roles. */
    void drop() {
        asDba("DROP SCHEMA IF EXISTS " + SCHEMA + " CASCADE", dropRole(ANALYST), dropRole(BANK_APP));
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
        try (Connection connection = dba(); var statement = connection.createStatement();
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
        try (Connection connection = dba(); var statement = connection.createStatement();
                var rows = statement.executeQuery(sql)) {
            return rows.next() ? rows.getString(1) : null;
        } catch (final SQLException exception) {
            throw new IllegalStateException(exception);
        }
    }

    private static void asDba(final String... statements) {
        try (Connection connection = dba()) {
            DatabaseCollisions.execute(connection, statements);
        } catch (final SQLException exception) {
            throw new IllegalStateException(exception);
        }
    }

    private static Connection dba() throws SQLException {
        final PostgreSQLContainer container = SharedTestDatabase.container();
        return DriverManager.getConnection(SharedTestDatabase.verifiedJdbcUrl(), container.getUsername(),
                container.getPassword());
    }
}
