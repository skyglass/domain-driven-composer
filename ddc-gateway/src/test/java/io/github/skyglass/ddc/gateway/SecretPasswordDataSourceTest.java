package io.github.skyglass.ddc.gateway;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;

import java.sql.Connection;
import java.sql.Driver;
import java.sql.DriverManager;
import java.sql.DriverPropertyInfo;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.List;
import java.util.Properties;
import java.util.concurrent.atomic.AtomicReference;
import java.util.logging.Logger;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import com.zaxxer.hikari.HikariDataSource;

class SecretPasswordDataSourceTest {
    private static final String URL = "jdbc:ddc-secret-test:configuration";

    private final List<Properties> logins = new ArrayList<>();
    private final Driver driver = new RecordingDriver(logins);

    @BeforeEach
    void registerTheDriver() throws SQLException {
        DriverManager.registerDriver(driver);
    }

    @AfterEach
    void deregisterTheDriver() throws SQLException {
        DriverManager.deregisterDriver(driver);
    }

    // [utest -> dsn~secrets-from-vault~1]
    @Test
    void opensEveryConnectionWithThePasswordReadAtThatMoment() throws SQLException {
        final AtomicReference<String> current = new AtomicReference<>("first");
        final SecretPasswordDataSource source = new SecretPasswordDataSource(URL, "ddc",
                SecretReference.parse("vault:secret/ddc/db#password"), reference -> Secret.of(current.get()));
        source.getConnection().close();
        current.set("rotated");
        source.getConnection().close();
        assertThat(logins).extracting(login -> login.getProperty("password")).containsExactly("first", "rotated");
        assertThat(logins).extracting(login -> login.getProperty("user")).containsOnly("ddc");
        assertThat(logins).extracting(login -> login.getProperty("loginTimeout")).containsOnly("10");
        assertThat(logins).extracting(login -> login.getProperty("connectTimeout")).containsOnly("10");
        assertThatThrownBy(() -> source.getConnection("other", "password")).isInstanceOf(SQLException.class);
    }

    @Test
    void thePoolOfTheConfigurationDatabaseDrawsFromIt() {
        try (HikariDataSource pool = new ConfigurationDatabaseConfiguration().dataSource(URL, "ddc", "env:X",
                reference -> Secret.of("x"))) {
            assertThat(pool.getPoolName()).isEqualTo("configuration-database");
            assertThat(pool.getDataSource()).isInstanceOf(SecretPasswordDataSource.class);
        }
    }

    /** A driver of {@link #URL} that records the login of every connection. */
    private record RecordingDriver(List<Properties> logins) implements Driver {
        @Override
        public Connection connect(final String url, final Properties info) {
            if (!acceptsURL(url)) {
                return null;
            }
            logins.add((Properties) info.clone());
            return mock(Connection.class);
        }

        @Override
        public boolean acceptsURL(final String url) {
            return URL.equals(url);
        }

        @Override
        public DriverPropertyInfo[] getPropertyInfo(final String url, final Properties info) {
            return new DriverPropertyInfo[0];
        }

        @Override
        public int getMajorVersion() {
            return 1;
        }

        @Override
        public int getMinorVersion() {
            return 0;
        }

        @Override
        public boolean jdbcCompliant() {
            return false;
        }

        @Override
        public Logger getParentLogger() {
            return Logger.getGlobal();
        }
    }
}
