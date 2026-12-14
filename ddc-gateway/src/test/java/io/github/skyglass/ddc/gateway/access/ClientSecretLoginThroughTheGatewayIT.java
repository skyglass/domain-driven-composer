package io.github.skyglass.ddc.gateway.access;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.catchThrowableOfType;
import static org.awaitility.Awaitility.await;

import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.SQLException;
import java.sql.Statement;
import java.time.Duration;
import java.util.List;

import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;

import io.github.skyglass.ddc.gateway.TestConfigurationDatabase;
import io.github.skyglass.ddc.gateway.TestProtocolConnector;
import io.github.skyglass.ddc.gateway.TraefikTcpEntryPoint;
import io.github.skyglass.ddc.testsupport.KeycloakFixture;
import io.github.skyglass.ddc.testsupport.TestCertificateAuthority;

/**
 * A client-secret login end to end ({@code ddc.gateway.protocol.password-logins=client-secret}): the client's ID is the
 * role and its secret the password; the gateway gets the client's token from the real Keycloak, with its DPoP proof,
 * and PostgreSQL 18 with its OpenID validator authenticates it (ADR-61).
 */
@Tag("Slow")
@Tag("ReverseProxy") // Traefik of its own, beside the shared Keycloak (ADR-35)
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT, properties = "ddc.gateway.protocol.password-logins=client-secret")
class ClientSecretLoginThroughTheGatewayIT {
    private static final int PORT = TestProtocolConnector.freePort();

    @DynamicPropertySource
    static void gateway(final DynamicPropertyRegistry registry) {
        TestConfigurationDatabase.register(registry);
        TestProtocolConnector.register(registry, PORT);
        OpenidReferenceDatabase.register(registry);
    }

    // [itest -> dsn~pluggable-openid-provider~1]
    @Test
    void aClientLogsInWithItsSecretAsItsOwnRole() throws SQLException {
        try (Connection session = DriverManager.getConnection(TestProtocolConnector.jdbcUrl(PORT,
                OpenidReferenceDatabase.REFERENCE, ""), TokenLoginThroughTheGatewayIT.login("payments_feed",
                        KeycloakFixture.clientSecret("payments_feed")));
                Statement statement = session.createStatement()) {
            assertThat(TokenLoginThroughTheGatewayIT.currentUser(statement)).isEqualTo("payments_feed");
            statement.executeQuery("SELECT count(*) FROM granted").close();
        }
    }

    // [itest -> dsn~postgresql-protocol-entry-point~1]
    @Test
    void aClientLogsInWithItsSecretThroughTraefik() throws SQLException {
        try (TraefikTcpEntryPoint traefik = new TraefikTcpEntryPoint(PORT);
                Connection session = DriverManager.getConnection("jdbc:postgresql://localhost:" + traefik.port() + "/"
                        + OpenidReferenceDatabase.REFERENCE + "?sslmode=verify-full&sslrootcert="
                        + TestCertificateAuthority.shared().caCertificate(), TokenLoginThroughTheGatewayIT.login(
                                "payments_feed", KeycloakFixture.clientSecret("payments_feed")));
                Statement statement = session.createStatement()) {
            assertThat(TokenLoginThroughTheGatewayIT.currentUser(statement)).isEqualTo("payments_feed");
        }
    }

    // [itest -> dsn~postgresql-authorizes-keycloak-admits~1]
    @Test
    void endsTheOpenSessionOfAClientTheAdministratorDisabledAtItsNextRenewal() throws SQLException {
        final KeycloakFixture keycloak = KeycloakFixture.shared();
        final KeycloakFixture.ServiceClient client = OpenidReferenceDatabase.newSecretClient(Duration.ofSeconds(10));
        try (Connection session = DriverManager.getConnection(TestProtocolConnector.jdbcUrl(PORT,
                OpenidReferenceDatabase.REFERENCE, ""), TokenLoginThroughTheGatewayIT.login(client.clientId(),
                        client.secret()));
                Statement statement = session.createStatement()) {
            assertThat(TokenLoginThroughTheGatewayIT.currentUser(statement)).isEqualTo(client.clientId());
            keycloak.disable(client);
            await().atMost(Duration.ofSeconds(20)).untilAsserted(() -> {
                final SQLException ended = catchThrowableOfType(SQLException.class,
                        () -> TokenLoginThroughTheGatewayIT.currentUser(statement));
                assertThat((Throwable) ended).isNotNull();
                assertThat(ended.getSQLState()).startsWith("08");
                assertThat(ended.getMessage()).contains("E-DDC-36");
            });
        } finally {
            keycloak.deleteClient(client);
        }
    }

    // [itest -> dsn~postgresql-authorizes-keycloak-admits~1]
    @Test
    void refusesAWrongSecretAnUnknownClientAndADisabledClientAlike() {
        final KeycloakFixture keycloak = KeycloakFixture.shared();
        final KeycloakFixture.ServiceClient disabled = keycloak.newClient("feed", "ddc-gateway-client");
        try {
            keycloak.disable(disabled);
            final List<SQLException> refusals = List.of(refusal("payments_feed", "wrong-secret"),
                    refusal("feed-unknown", "a-secret"), refusal(disabled.clientId(), disabled.secret()));
            assertThat(refusals).allSatisfy(refusal -> assertThat(refusal.getSQLState()).isEqualTo("28P01"));
            assertThat(refusals.stream().map(refusal -> refusal.getMessage().replace("payments_feed", "CLIENT")
                    .replace("feed-unknown", "CLIENT").replace(disabled.clientId(), "CLIENT")).distinct())
                    .singleElement().asString().contains("E-DDC-81")
                    .contains("password authentication failed for user");
        } finally {
            keycloak.deleteClient(disabled);
        }
    }

    private static SQLException refusal(final String client, final String secret) {
        return catchThrowableOfType(SQLException.class, () -> DriverManager.getConnection(TestProtocolConnector
                .jdbcUrl(PORT, OpenidReferenceDatabase.REFERENCE, ""), TokenLoginThroughTheGatewayIT.login(client,
                        secret)).close());
    }
}
