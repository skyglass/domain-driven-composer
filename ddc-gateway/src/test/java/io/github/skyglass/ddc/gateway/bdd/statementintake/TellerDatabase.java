package io.github.skyglass.ddc.gateway.bdd.statementintake;

import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.Properties;
import java.util.UUID;

import org.testcontainers.postgresql.PostgreSQLContainer;

import io.github.skyglass.ddc.gateway.TestProtocolConnector;
import io.github.skyglass.ddc.testsupport.SharedTestDatabase;

/**
 * The DBA fixture of Rewind Bank's teller on the shared PostgreSQL container: its role with a password of the
 * scenario, and its schemas {@code accounts} and {@code transfers} with their grants; it drops them afterwards. Its
 * connections log in through the gateway or directly, as the teller.
 */
public final class TellerDatabase {
    /** The teller's role. */
    public static final String ROLE = "teller";

    private final String password = UUID.randomUUID().toString();

    /** @return the teller's password of this scenario */
    public String password() {
        return this.password;
    }

    /** Creates the teller's role with its password. */
    public void createRole() {
        dropAll();
        asDba("CREATE ROLE " + ROLE + " LOGIN PASSWORD '" + this.password + "'");
    }

    /** Creates the schemas {@code accounts} and {@code transfers} with one table each, and the teller's grants. */
    public void createSchemas() {
        asDba("CREATE SCHEMA accounts", "CREATE SCHEMA transfers",
                "CREATE TABLE accounts.account (id integer PRIMARY KEY, balance numeric NOT NULL DEFAULT 0)",
                "CREATE TABLE transfers.transfer (id integer PRIMARY KEY, amount numeric NOT NULL)",
                "GRANT USAGE ON SCHEMA accounts, transfers TO " + ROLE,
                "GRANT SELECT, INSERT, UPDATE, DELETE ON ALL TABLES IN SCHEMA accounts, transfers TO " + ROLE);
    }

    /**
     * @param table a table of the teller's schemas
     * @param rows  how many rows it holds afterwards, numbered from 1
     */
    public void fill(final String table, final int rows) {
        asDba("DELETE FROM " + table, "INSERT INTO " + table + " (id) SELECT generate_series(1, " + rows + ")");
    }

    /**
     * @param database the database the login names, a reference's name
     * @param options  further URL options
     * @return the teller's connection through the gateway
     * @throws SQLException if the gateway or the database refuses the login
     */
    public Connection throughTheGateway(final String database, final String options) throws SQLException {
        return DriverManager.getConnection(TestProtocolConnector.jdbcUrl(database, options), login(this.password));
    }

    /**
     * @return the teller's connection directly to the shared container
     * @throws SQLException if the database refuses the login
     */
    public Connection directly() throws SQLException {
        return DriverManager.getConnection(SharedTestDatabase.verifiedJdbcUrl(), login(this.password));
    }

    /** Drops the teller's schemas and role. */
    public void dropAll() {
        asDba("DROP SCHEMA IF EXISTS accounts, transfers CASCADE",
                "DO $$ BEGIN IF EXISTS (SELECT FROM pg_roles WHERE rolname = '" + ROLE + "') THEN "
                        + "DROP OWNED BY " + ROLE + "; DROP ROLE " + ROLE + "; END IF; END $$");
    }

    private static Properties login(final String password) {
        final Properties login = new Properties();
        login.setProperty("user", ROLE);
        login.setProperty("password", password);
        return login;
    }

    private static void asDba(final String... statements) {
        final PostgreSQLContainer container = SharedTestDatabase.container();
        try (Connection connection = DriverManager.getConnection(SharedTestDatabase.verifiedJdbcUrl(),
                container.getUsername(), container.getPassword()); Statement statement = connection.createStatement()) {
            for (final String sql : statements) {
                statement.execute(sql);
            }
        } catch (final SQLException exception) {
            throw new IllegalStateException(exception);
        }
    }
}
