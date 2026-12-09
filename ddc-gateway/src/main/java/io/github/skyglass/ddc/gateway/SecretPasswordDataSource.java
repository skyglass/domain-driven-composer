package io.github.skyglass.ddc.gateway;

import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.SQLException;
import java.util.Objects;
import java.util.Properties;

import org.springframework.jdbc.datasource.AbstractDataSource;

/**
 * Opens every physical connection, with a login timeout, with the password its secret reference names at that moment (ADR-137), so a rotated
 * password takes effect at the next connection without a restart. A pool draws its new connections from it; the JDBC
 * URL chooses the driver, so it knows no database.
 */
public final class SecretPasswordDataSource extends AbstractDataSource {
    /** How long, in seconds, connecting and logging in may take, so a login never hangs on an unreachable database. */
    static final int LOGIN_TIMEOUT_SECONDS = 10;

    private final String jdbcUrl;
    private final String username;
    private final SecretReference password;
    private final SecretStore secrets;

    /**
     * @param jdbcUrl  the database's JDBC URL
     * @param username the login
     * @param password the reference of the login's password
     * @param secrets  the store that reads the password for every connection
     */
    public SecretPasswordDataSource(final String jdbcUrl, final String username, final SecretReference password,
            final SecretStore secrets) {
        this.jdbcUrl = Objects.requireNonNull(jdbcUrl, "jdbcUrl must not be null");
        this.username = Objects.requireNonNull(username, "username must not be null");
        this.password = Objects.requireNonNull(password, "password must not be null");
        this.secrets = Objects.requireNonNull(secrets, "secrets must not be null");
    }

    @Override
    // [impl -> dsn~secrets-from-vault~1]
    public Connection getConnection() throws SQLException {
        final Properties login = new Properties();
        login.setProperty("user", this.username);
        login.setProperty("loginTimeout", String.valueOf(LOGIN_TIMEOUT_SECONDS));
        login.setProperty("connectTimeout", String.valueOf(LOGIN_TIMEOUT_SECONDS));
        this.secrets.read(this.password).use(characters -> login.put("password", new String(characters)));
        return DriverManager.getConnection(this.jdbcUrl, login);
    }

    /**
     * @throws SQLException always: the login is the configured one, with the password of its reference
     */
    @Override
    public Connection getConnection(final String user, final String pass) throws SQLException {
        throw new SQLException("Only the configured login connects; call getConnection().");
    }
}
