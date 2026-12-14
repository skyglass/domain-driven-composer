package io.github.skyglass.ddc.jdbc;

import java.io.IOException;
import java.io.InputStream;
import java.sql.Connection;
import java.sql.Driver;
import java.sql.DriverManager;
import java.sql.DriverPropertyInfo;
import java.sql.SQLException;
import java.sql.SQLFeatureNotSupportedException;
import java.util.Properties;
import java.util.logging.Logger;

import io.github.skyglass.ddc.errors.ErrorMessage;

/**
 * The gateway's JDBC driver for the URL {@code jdbc:ddc://host[:port]/database?provider=postgresql}: a thin driver over
 * the gateway's database-neutral protocol, whose types, metadata, and errors are the database's (ADR-153).
 */
public final class DdcDriver implements Driver {
    /** The driver's name, which {@code DatabaseMetaData.getDriverName} reports. */
    public static final String NAME = "Domain-Driven Composer JDBC Driver";
    /** The driver's version. */
    public static final String VERSION = version();
    private static final String[] PROPERTIES = { "user", "password", "login", "accessToken", "refreshToken", "provider",
            "currentSchema", "ApplicationName", "readOnly", "defaultRowFetchSize", "fetchesAhead", "loginTimeout", "sslmode",
            "sslrootcert", "sslfingerprint" };

    static {
        register(new DdcDriver());
    }

    static void register(final DdcDriver driver) {
        try {
            DriverManager.registerDriver(driver);
        } catch (final SQLException exception) {
            throw new IllegalStateException(ErrorMessage.failure("F-JDBC-7")
                    .message("The driver cannot register itself with the DriverManager.")
                    .mitigation("Check the JVM's security settings for java.sql.").toString(), exception);
        }
    }

    private static String version() {
        try (InputStream stream = DdcDriver.class.getResourceAsStream("ddc-jdbc.properties")) {
            final Properties properties = new Properties();
            if (stream != null) {
                properties.load(stream);
            }
            return properties.getProperty("version", "0.0.0");
        } catch (final IOException exception) {
            return "0.0.0";
        }
    }

    @Override
    public Connection connect(final String url, final Properties info) throws SQLException {
        if (!acceptsURL(url)) {
            return null;
        }
        return DdcConnection.open(ConnectionSettings.parse(url, info));
    }

    @Override
    public boolean acceptsURL(final String url) {
        return url != null && url.startsWith(ConnectionSettings.PREFIX);
    }

    @Override
    public DriverPropertyInfo[] getPropertyInfo(final String url, final Properties info) {
        final DriverPropertyInfo[] properties = new DriverPropertyInfo[PROPERTIES.length];
        for (int index = 0; index < PROPERTIES.length; index++) {
            properties[index] = new DriverPropertyInfo(PROPERTIES[index],
                    info == null ? null : info.getProperty(PROPERTIES[index]));
        }
        return properties;
    }

    @Override
    public int getMajorVersion() {
        return part(0);
    }

    @Override
    public int getMinorVersion() {
        return part(1);
    }

    static int part(final int index) {
        final String[] parts = VERSION.split("[.-]");
        try {
            return index < parts.length ? Integer.parseInt(parts[index]) : 0;
        } catch (final NumberFormatException exception) {
            return 0;
        }
    }

    @Override
    public boolean jdbcCompliant() {
        return false;
    }

    @Override
    public Logger getParentLogger() throws SQLFeatureNotSupportedException {
        throw Unsupported.feature("Driver.getParentLogger");
    }
}
