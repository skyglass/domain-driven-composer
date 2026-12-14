package io.github.skyglass.ddc.gateway.intake;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.catchThrowableOfType;
import static org.awaitility.Awaitility.await;

import java.io.IOException;
import java.nio.file.Path;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Properties;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.Supplier;

import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.MethodOrderer;
import org.junit.jupiter.api.Order;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestMethodOrder;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;

import io.github.skyglass.ddc.gateway.GatewayProcess;
import io.github.skyglass.ddc.gateway.TestConfigurationDatabase;
import io.github.skyglass.ddc.gateway.TestProtocolConnector;
import io.github.skyglass.ddc.gateway.TraefikTcpEntryPoint;
import io.github.skyglass.ddc.gateway.access.OpenidReferenceDatabase;
import io.github.skyglass.ddc.testsupport.KeycloakFixture;
import io.github.skyglass.ddc.testsupport.TestCertificateAuthority;

/**
 * {@code ddc-jdbc} as in production: through one Traefik address in front of two gateway instances, with TLS passed
 * through and the real Keycloak of the test realm. The driver logs in with a token and a client secret, is refused with
 * a message that says what to do, reconnects with a fresh token from its supplier after the gateway ended its expired
 * session, and reconnects to the running instance after the other one drained or crashed, between statements and
 * without an error to the application (ADR-195). The second instance runs in a JVM of its own.
 */
@Tag("Slow")
@Tag("ReverseProxy") // Traefik of its own, beside the shared Keycloak (ADR-35)
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@TestMethodOrder(MethodOrderer.OrderAnnotation.class)
class JavaClientThroughTraefikIT {
    private static final int PROTOCOL_PORT = TestProtocolConnector.freePort();
    private static final int WEBSOCKET_PORT = TestProtocolConnector.freePort();
    private static final int OTHER_PROTOCOL_PORT = TestProtocolConnector.freePort();
    private static final int OTHER_WEBSOCKET_PORT = TestProtocolConnector.freePort();
    private static final int ENTRY_POINT = 8765;
    /** Longer than Traefik's health check interval of 500 ms, so that a stopped instance is out of rotation. */
    private static final Duration HEALTH_CHECKED = Duration.ofMillis(1500);
    private static TraefikTcpEntryPoint traefik;
    private static GatewayProcess other;

    @DynamicPropertySource
    static void gateway(final DynamicPropertyRegistry registry) {
        properties(registry, PROTOCOL_PORT, WEBSOCKET_PORT);
    }

    private static void properties(final DynamicPropertyRegistry registry, final int protocolPort,
            final int webSocketPort) {
        TestConfigurationDatabase.register(registry);
        TestProtocolConnector.register(registry, protocolPort);
        OpenidReferenceDatabase.register(registry);
        registry.add("ddc.gateway.ws.port", () -> webSocketPort);
        registry.add("ddc.gateway.protocol.password-logins", () -> "client-secret");
    }

    @BeforeAll
    static void start() throws IOException {
        traefik = new TraefikTcpEntryPoint(List.of(new TraefikTcpEntryPoint.EntryPoint("websocket", ENTRY_POINT,
                List.of(WEBSOCKET_PORT, OTHER_WEBSOCKET_PORT))), true);
        startTheOtherInstance();
    }

    private static void startTheOtherInstance() throws IOException {
        other = GatewayProcess.start(registry -> properties(registry, OTHER_PROTOCOL_PORT, OTHER_WEBSOCKET_PORT),
                List.of("-Xmx512m"), Path.of("target", "java-client-through-traefik", "other-instance.log"));
    }

    @AfterAll
    static void stop() {
        if (other != null) {
            other.close();
        }
        if (traefik != null) {
            traefik.close();
        }
    }

    // [itest -> dsn~jdbc-driver-over-the-gateway-protocol~1]
    @Order(1)
    @Test
    void theDriverLogsInThroughTraefikWithATokenAndAClientSecret() throws SQLException {
        final Properties token = new Properties();
        token.setProperty("user", "bank_app");
        token.setProperty("accessToken", tokenWithTheDatabaseScope("bank-app"));
        try (Connection connection = DriverManager.getConnection(throughTraefik(), token)) {
            assertThat(currentUser(connection)).isEqualTo("bank_app");
        }
        try (Connection connection = DriverManager.getConnection(throughTraefik("&login=client-secret"),
                clientSecret("payments_feed", KeycloakFixture.clientSecret("payments_feed")))) {
            assertThat(currentUser(connection)).isEqualTo("payments_feed");
        }
    }

    // [itest -> dsn~jdbc-driver-over-the-gateway-protocol~1]
    @Order(2)
    @Test
    void aWrongSecretAnExpiredTokenAndATokenWithoutTheDatabaseScopeAreRefusedWithWhatToDo() {
        final SQLException wrongSecret = catchThrowableOfType(SQLException.class, () -> DriverManager.getConnection(
                throughTraefik("&login=client-secret"), clientSecret("payments_feed", "wrong")));
        assertThat(wrongSecret.getSQLState()).startsWith("28");
        assertThat(wrongSecret.getMessage()).doesNotContain("wrong");
        final SQLException expired = catchThrowableOfType(SQLException.class, () -> DriverManager.getConnection(
                throughTraefik(), token(signedToken(Instant.now().minusSeconds(60)))));
        assertThat(expired.getSQLState()).isEqualTo("28000");
        assertThat(expired.getMessage()).containsIgnoringCase("expir");
        final SQLException withoutScope = catchThrowableOfType(SQLException.class, () -> DriverManager.getConnection(
                throughTraefik(), token(KeycloakFixture.shared().clientToken("bank-app"))));
        assertThat(withoutScope.getSQLState()).isEqualTo("28000");
        assertThat(withoutScope.getMessage()).startsWith("E-DDC-57").contains(OpenidReferenceDatabase.DATABASE_SCOPE);
    }

    // [itest -> dsn~jdbc-driver-reconnects-only-between-statements~1]
    @Order(3)
    @Test
    void theDriverReconnectsWithAFreshTokenFromItsSupplierAfterTheGatewayEndedItsExpiredSession() throws SQLException {
        final AtomicInteger issued = new AtomicInteger();
        final Properties login = new Properties();
        login.setProperty("user", "bank_app");
        login.put("ddc.tokenSupplier", (Supplier<String>) () -> {
            issued.incrementAndGet();
            return signedToken(Instant.now().plusSeconds(4));
        });
        try (Connection connection = DriverManager.getConnection(throughTraefik(), login)) {
            assertThat(currentUser(connection)).isEqualTo("bank_app");
            await().atMost(Duration.ofSeconds(15)).until(() -> !connection.isValid(1));
            assertThat(currentUser(connection)).isEqualTo("bank_app");
        }
        assertThat(issued).hasValue(2);
    }

    // [itest -> dsn~jdbc-driver-reconnects-only-between-statements~1]
    @Order(4)
    @Test
    void theDriverReconnectsToTheSameAddressWhenAnInstanceDrains() throws Exception {
        final List<Connection> connections = connectionsOnBothInstances();
        other.close();
        await().pollDelay(HEALTH_CHECKED).until(() -> true);
        try {
            for (final Connection connection : connections) {
                assertThat(currentUser(connection)).isEqualTo("bank_app");
            }
        } finally {
            close(connections);
            startTheOtherInstance();
        }
    }

    // [itest -> dsn~jdbc-driver-reconnects-only-between-statements~1]
    @Order(5)
    @Test
    void theDriverReconnectsToTheSameAddressWhenAnInstanceCrashes() throws Exception {
        final List<Connection> connections = connectionsOnBothInstances();
        other.kill();
        await().pollDelay(HEALTH_CHECKED).until(() -> true);
        try {
            for (final Connection connection : connections) {
                assertThat(currentUser(connection)).isEqualTo("bank_app");
            }
        } finally {
            close(connections);
        }
    }

    /** @return connections through Traefik, which balances them over both instances */
    private static List<Connection> connectionsOnBothInstances() throws SQLException {
        final List<Connection> connections = new ArrayList<>();
        for (int i = 0; i < 4; i++) {
            final Connection connection = DriverManager.getConnection(throughTraefik(),
                    token(tokenWithTheDatabaseScope("bank-app")));
            assertThat(currentUser(connection)).isEqualTo("bank_app");
            connections.add(connection);
        }
        return connections;
    }

    private static void close(final List<Connection> connections) throws SQLException {
        for (final Connection connection : connections) {
            connection.close();
        }
    }

    private static String throughTraefik() {
        return throughTraefik("");
    }

    private static String throughTraefik(final String options) {
        return "jdbc:ddc://localhost:" + traefik.port() + "/" + OpenidReferenceDatabase.REFERENCE + "?sslrootcert="
                + TestCertificateAuthority.shared().caCertificate() + options;
    }

    private static Properties token(final String token) {
        final Properties login = new Properties();
        login.setProperty("user", "bank_app");
        login.setProperty("accessToken", token);
        return login;
    }

    private static Properties clientSecret(final String client, final String secret) {
        final Properties login = new Properties();
        login.setProperty("user", client);
        login.setProperty("password", secret);
        return login;
    }

    /** @return a token of {@code bank-app} with the database's scope, signed with the realm's key, that expires then */
    private static String signedToken(final Instant expiry) {
        final long exp = expiry.getEpochSecond();
        return KeycloakFixture.shared().signedToken(("{\"iss\":\"%s\",\"sub\":\"%s\",\"aud\":\"account\","
                + "\"azp\":\"bank-app\",\"scope\":\"%s\","
                + "\"realm_access\":{\"roles\":[\"ddc-gateway-client\"]},\"iat\":%d,"
                + "\"exp\":%d}").formatted(KeycloakFixture.issuer(),
                        KeycloakFixture.shared().subjectOf("service-account-bank-app"),
                        OpenidReferenceDatabase.DATABASE_SCOPE, exp - 300, exp));
    }

    private static String tokenWithTheDatabaseScope(final String client) {
        return KeycloakFixture.field(KeycloakFixture.shared().requestToken(Map.of("grant_type", "client_credentials",
                "client_id", client, "client_secret", KeycloakFixture.clientSecret(client), "scope",
                OpenidReferenceDatabase.DATABASE_SCOPE), null), "access_token");
    }

    private static String currentUser(final Connection connection) throws SQLException {
        try (Statement statement = connection.createStatement();
                ResultSet user = statement.executeQuery("SELECT current_user")) {
            user.next();
            return user.getString(1);
        }
    }
}
