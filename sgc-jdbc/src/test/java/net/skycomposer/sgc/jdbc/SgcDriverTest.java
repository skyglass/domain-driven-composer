package net.skycomposer.sgc.jdbc;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.sql.Driver;
import java.sql.DriverManager;
import java.sql.DriverPropertyInfo;
import java.sql.SQLException;
import java.sql.SQLFeatureNotSupportedException;
import java.util.Arrays;
import java.util.Collections;
import java.util.Properties;

import org.junit.jupiter.api.Test;

class SgcDriverTest {
    private final SgcDriver driver = new SgcDriver();

    @Test
    void registersItselfAndAnswersOnlyItsOwnUrls() throws SQLException {
        assertThat(Collections.list(DriverManager.getDrivers())).anyMatch(SgcDriver.class::isInstance);
        assertThat(this.driver.acceptsURL("jdbc:sgc://gateway/bank")).isTrue();
        assertThat(this.driver.acceptsURL("jdbc:postgresql://gateway/bank")).isFalse();
        assertThat(this.driver.acceptsURL(null)).isFalse();
        assertThat(this.driver.connect("jdbc:postgresql://gateway/bank", new Properties())).isNull();
        assertThatThrownBy(() -> this.driver.connect("jdbc:sgc://gateway/bank?sslmode=disable", new Properties()))
                .isInstanceOf(SQLException.class).hasMessageContaining("sslmode");
    }

    @Test
    void namesItsVersionAndOptions() {
        assertThat(SgcDriver.VERSION).matches("\\d+\\.\\d+\\.\\d+.*");
        assertThat(this.driver.getMajorVersion()).isEqualTo(SgcDriver.part(0));
        assertThat(this.driver.getMinorVersion()).isEqualTo(SgcDriver.part(1));
        assertThat(SgcDriver.part(9)).isZero();
        assertThat(this.driver.jdbcCompliant()).isFalse();
        final Properties login = new Properties();
        login.setProperty("user", "bank-app");
        final DriverPropertyInfo[] options = this.driver.getPropertyInfo("jdbc:sgc://gateway/bank", login);
        assertThat(Arrays.stream(options).map(option -> option.name)).contains("user", "accessToken", "sslmode",
                "ApplicationName");
        assertThat(Arrays.stream(options).filter(option -> "user".equals(option.name)).findFirst().orElseThrow().value)
                .isEqualTo("bank-app");
        assertThat(this.driver.getPropertyInfo("jdbc:sgc://gateway/bank", null)).allMatch(option -> option.value == null);
    }

    @Test
    void hasNoParentLogger() {
        final Driver plain = this.driver;
        assertThatThrownBy(plain::getParentLogger).isInstanceOf(SQLFeatureNotSupportedException.class);
    }
}
