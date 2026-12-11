package io.github.skyglass.ddc.gateway.intake;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.catchThrowableOfType;

import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.Map;
import java.util.Properties;
import java.util.UUID;

import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;

import io.github.skyglass.ddc.gateway.TestConfigurationDatabase;
import io.github.skyglass.ddc.gateway.TestProtocolConnector;
import io.github.skyglass.ddc.gateway.access.OpenidReferenceDatabase;
import io.github.skyglass.ddc.testsupport.KeycloakFixture;
import io.github.skyglass.ddc.testsupport.TestCertificateAuthority;

/**
 * A Java client writes through the gateway with {@code ddc-jdbc} and its own login, end to end: the real Keycloak issues
 * the token or takes the client's secret, PostgreSQL 18 with its OpenID validator authenticates the client's own role,
 * and the role's grants decide what it may write (ADR-153).
 */
@Tag("Slow")
@Tag("Keycloak") // the shared Keycloak and the OpenID reference database (ADR-35)
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT, properties = "ddc.gateway.protocol.password-logins=client-secret")
class JavaClientWritesWithItsOwnLoginIT {
    private static final int PROTOCOL_PORT = TestProtocolConnector.freePort();
    private static final int WEBSOCKET_PORT = TestProtocolConnector.freePort();
    private static final String LEDGER = "bank_app.ledger";

    @DynamicPropertySource
    static void gateway(final DynamicPropertyRegistry registry) {
        TestConfigurationDatabase.register(registry);
        TestProtocolConnector.register(registry, PROTOCOL_PORT);
        OpenidReferenceDatabase.register(registry);
        registry.add("ddc.gateway.ws.port", () -> WEBSOCKET_PORT);
    }

    // [itest -> dsn~jdbc-driver-over-the-gateway-protocol~1]
    @Test
    void aClientWritesWithItsKeycloakTokenAsItsOwnRole() throws SQLException {
        final String entry = "entry-" + UUID.randomUUID();
        final Properties login = new Properties();
        login.setProperty("user", "bank_app");
        login.setProperty("accessToken", tokenWithTheDatabaseScope("bank-app"));
        try (Connection connection = DriverManager.getConnection(url(), login);
                Statement statement = connection.createStatement()) {
            statement.execute("CREATE TABLE IF NOT EXISTS " + LEDGER + " (entry text PRIMARY KEY, amount int NOT NULL,"
                    + " written_by text NOT NULL DEFAULT current_user)");
            assertThat(statement.executeUpdate("INSERT INTO " + LEDGER + " (entry, amount) VALUES ('" + entry
                    + "', 250)")).isEqualTo(1);
            try (ResultSet rows = statement.executeQuery("SELECT amount, written_by FROM " + LEDGER + " WHERE entry = '"
                    + entry + "'")) {
                assertThat(rows.next()).isTrue();
                assertThat(rows.getInt(1)).isEqualTo(250);
                assertThat(rows.getString(2)).isEqualTo("bank_app");
            }
        }
        assertThat(OpenidReferenceDatabase.queryAsDba("SELECT amount, written_by FROM " + LEDGER + " WHERE entry = '"
                + entry + "'")).isEqualTo("250|bank_app");
    }

    // [itest -> dsn~jdbc-driver-over-the-gateway-protocol~1]
    @Test
    void theDatabaseRefusesAClientWhoseRoleLacksTheGrant() throws SQLException {
        aClientWritesWithItsKeycloakTokenAsItsOwnRole();
        final Properties login = new Properties();
        login.setProperty("user", "payments_feed");
        login.setProperty("password", KeycloakFixture.clientSecret("payments_feed"));
        login.setProperty("login", "client-secret");
        try (Connection connection = DriverManager.getConnection(url(), login);
                Statement statement = connection.createStatement()) {
            try (ResultSet rows = statement.executeQuery("SELECT current_user")) {
                assertThat(rows.next()).isTrue();
                assertThat(rows.getString(1)).isEqualTo("payments_feed");
            }
            final SQLException refused = catchThrowableOfType(SQLException.class, () -> statement.executeUpdate(
                    "INSERT INTO " + LEDGER + " (entry, amount) VALUES ('stolen', 1000000)"));
            assertThat(refused.getSQLState()).isEqualTo("42501");
            assertThat(refused.getMessage()).contains("permission denied for schema bank_app");
        }
        assertThat(OpenidReferenceDatabase.queryAsDba("SELECT count(*) FROM " + LEDGER + " WHERE entry = 'stolen'"))
                .isEqualTo("0");
    }

    private static String url() {
        return "jdbc:ddc://localhost:" + WEBSOCKET_PORT + "/" + OpenidReferenceDatabase.REFERENCE + "?sslrootcert="
                + TestCertificateAuthority.shared().caCertificate();
    }

    private static String tokenWithTheDatabaseScope(final String client) {
        return KeycloakFixture.field(KeycloakFixture.shared().requestToken(Map.of("grant_type", "client_credentials",
                "client_id", client, "client_secret", KeycloakFixture.clientSecret(client), "scope",
                OpenidReferenceDatabase.DATABASE_SCOPE), null), "access_token");
    }
}
