package io.github.skyglass.ddc.gateway.access;

import static org.assertj.core.api.Assertions.assertThat;

import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.SQLException;
import java.sql.Statement;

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
}
