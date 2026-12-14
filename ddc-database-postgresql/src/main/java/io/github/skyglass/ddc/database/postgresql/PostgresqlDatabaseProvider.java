package io.github.skyglass.ddc.database.postgresql;

import java.sql.Connection;
import java.sql.SQLException;
import java.util.EnumSet;
import java.util.Optional;
import java.util.Properties;
import java.util.Set;

import org.postgresql.Driver;

import io.github.skyglass.ddc.database.spi.DatabaseProvider;
import io.github.skyglass.ddc.database.spi.JdbcProviderSession;
import io.github.skyglass.ddc.database.spi.LoginCredentials;
import io.github.skyglass.ddc.database.spi.ProviderCapability;
import io.github.skyglass.ddc.database.spi.ProviderEndpoint;
import io.github.skyglass.ddc.database.spi.ProviderException;
import io.github.skyglass.ddc.database.spi.ProviderSession;
import io.github.skyglass.ddc.database.spi.ReferenceEndpoint;
import io.github.skyglass.ddc.database.spi.SqlDialect;
import io.github.skyglass.ddc.database.spi.StatementAnalyzer;
import io.github.skyglass.ddc.database.spi.StructureCatalog;
import io.github.skyglass.ddc.database.spi.WireProtocolServer;

/**
 * The PostgreSQL provider (ADR-151): sessions on PostgreSQL's own JDBC driver, logged in through the login shim with a
 * password or the client's token (DB-8), and the plugin's wire protocol, grammar, and dialect as its optional parts.
 */
public final class PostgresqlDatabaseProvider implements DatabaseProvider {
    /** The provider's name, also its addresses' scheme. */
    public static final String SCHEME = "postgresql";
    private static final String DISABLE = "disable";
    /** PostgreSQL's driver reports these as TIME and TIMESTAMP, and refuses to read them without their offset. */
    private static final java.util.Set<String> ZONED_TYPE_NAMES = java.util.Set.of("timestamptz", "timetz");
    private static final Driver DRIVER = new Driver();

    @Override
    public String name() {
        return SCHEME;
    }

    @Override
    public Set<ProviderCapability> capabilities() {
        return EnumSet.allOf(ProviderCapability.class);
    }

    // [impl -> dsn~pluggable-database-providers~1]
    @Override
    public ProviderSession open(final ProviderEndpoint endpoint, final LoginCredentials login)
            throws ProviderException {
        final String key = PostgresqlLoginShim.register(endpoint, login);
        final ReferenceEndpoint reference = endpoint.reference();
        final Properties properties = new Properties();
        properties.setProperty("user", login.user());
        if (login instanceof LoginCredentials.Password password) {
            properties.setProperty("password", new String(password.password().value()));
        }
        // the shim encrypts and verifies the database; the driver talks to the shim in memory
        properties.setProperty("sslmode", DISABLE);
        properties.setProperty("gssEncMode", DISABLE);
        properties.setProperty("channelBinding", DISABLE);
        properties.setProperty("socketFactory", PostgresqlLoginShim.SocketFactory.class.getName());
        properties.setProperty("socketFactoryArg", key);
        properties.setProperty("loginTimeout", String.valueOf(Math.max(1, endpoint.loginTimeout().toSeconds())));
        properties.setProperty("ApplicationName", "ddc-gateway");
        try {
            final Connection connection = DRIVER.connect("jdbc:postgresql://" + reference.host() + ":"
                    + reference.port() + "/" + reference.database(), properties);
            return new JdbcProviderSession(connection, () -> PostgresqlLoginShim.forget(key), ZONED_TYPE_NAMES);
        } catch (final SQLException exception) {
            PostgresqlLoginShim.forget(key);
            throw refused(exception);
        }
    }

    /** @return the shim's refusal with its error code when the database could not be reached, the database's otherwise */
    private static ProviderException refused(final SQLException exception) {
        for (Throwable cause = exception.getCause(); cause != null; cause = cause.getCause()) {
            if (cause.getMessage() != null && cause.getMessage().startsWith("E-PG-")) {
                return new ProviderException(PostgresqlWireProtocolServer.CONNECTION_FAILURE, cause.getMessage(),
                        exception);
            }
        }
        return JdbcProviderSession.refused(exception);
    }

    @Override
    public Optional<WireProtocolServer> wireProtocolServer() {
        return Optional.of(new PostgresqlWireProtocolServer());
    }

    @Override
    public Optional<StatementAnalyzer> statementAnalyzer() {
        return Optional.of(new PostgresqlStatementAnalyzer());
    }

    @Override
    public Optional<SqlDialect> sqlDialect() {
        return Optional.of(new PostgresqlDialect());
    }

    @Override
    public Optional<StructureCatalog> structureCatalog() {
        return Optional.of(new PostgresqlStructureCatalog());
    }
}
