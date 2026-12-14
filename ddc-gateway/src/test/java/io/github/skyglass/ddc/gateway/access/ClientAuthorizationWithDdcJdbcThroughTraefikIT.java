package io.github.skyglass.ddc.gateway.access;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.catchThrowableOfType;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.SQLException;
import java.util.List;
import java.util.Map;
import java.util.Properties;

import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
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
 * The refusals of {@code client-authorizer} for a client of {@code ddc-jdbc} through Traefik, against the real
 * Keycloak and PostgreSQL 18 (ADR-145): an account without {@code ddc-gateway-client} is refused at login with a
 * password and with a token, and a client the administrator disabled in Keycloak is refused at its next login.
 */
@Tag("Slow")
@Tag("ReverseProxy") // Traefik of its own, beside the shared Keycloak (ADR-35)
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
class ClientAuthorizationWithDdcJdbcThroughTraefikIT {
    private static final int PROTOCOL_PORT = TestProtocolConnector.freePort();
    private static final int WEBSOCKET_PORT = TestProtocolConnector.freePort();
    private static TraefikTcpEntryPoint traefik;
    private final KeycloakFixture keycloak = KeycloakFixture.shared();

    @DynamicPropertySource
    static void gateway(final DynamicPropertyRegistry registry) {
        TestConfigurationDatabase.register(registry);
        TestProtocolConnector.register(registry, PROTOCOL_PORT);
        OpenidReferenceDatabase.register(registry);
        registry.add("ddc.gateway.ws.port", () -> WEBSOCKET_PORT);
    }

    @BeforeAll
    static void start() {
        traefik = new TraefikTcpEntryPoint(List.of(new TraefikTcpEntryPoint.EntryPoint("websocket", 8765,
                List.of(WEBSOCKET_PORT))), true);
    }

    @AfterAll
    static void stop() {
        if (traefik != null) {
            traefik.close();
        }
    }

    // [itest -> dsn~postgresql-authorizes-keycloak-admits~1]
    @Test
    void refusesAPasswordAndATokenOfAnAccountWithoutTheRoleAndAdmitsBen() throws SQLException {
        try (Connection ben = DriverManager.getConnection(throughTraefik("&login=password"),
                login("user", "ben", "password", OpenidReferenceDatabase.BEN_PASSWORD))) {
            assertThat(ben.isValid(5)).isTrue();
        }
        final KeycloakFixture.Account person = OpenidReferenceDatabase.newPasswordPerson();
        try {
            assertThatThrownBy(() -> logIn(throughTraefik("&login=password"),
                    login("user", person.username(), "password", person.password())))
                    .isInstanceOf(SQLException.class).hasMessageContaining("E-DDC-74")
                    .hasMessageContaining("password authentication failed");
            final String token = KeycloakFixture.field(this.keycloak.requestToken(Map.of("grant_type", "password",
                    "client_id", "ddc-console", "username", person.username(), "password", person.password(),
                    "scope", OpenidReferenceDatabase.DATABASE_SCOPE), null), "access_token");
            assertThatThrownBy(() -> logIn(throughTraefik(""),
                    login("user", "bank_app", "accessToken", token)))
                    .isInstanceOf(SQLException.class).hasMessageContaining("E-DDC-34");
        } finally {
            this.keycloak.deleteAccount(person);
        }
    }

    // [itest -> dsn~postgresql-authorizes-keycloak-admits~1]
    @Test
    void refusesAClientTheAdministratorDisabledAtItsNextLogin() {
        final KeycloakFixture.ServiceClient client = this.keycloak.newClient("feed", "ddc-gateway-client");
        try {
            // enabled, the client gets its token and reaches PostgreSQL, which has no role mapped to its subject
            assertThatThrownBy(() -> logIn(throughTraefik("&login=client-secret"),
                    login("user", client.clientId(), "password", client.secret())))
                    .isInstanceOf(SQLException.class).hasMessageNotContaining("E-DDC-81");
            this.keycloak.disable(client);
            assertThatThrownBy(() -> logIn(throughTraefik("&login=client-secret"),
                    login("user", client.clientId(), "password", client.secret())))
                    .isInstanceOf(SQLException.class).hasMessageContaining("E-DDC-81");
        } finally {
            this.keycloak.deleteClient(client);
        }
    }

    // [itest -> dsn~postgresql-authorizes-keycloak-admits~1]
    @Test
    void refusesAWrongSecretAnUnknownClientAndADisabledClientAlike() {
        final KeycloakFixture.ServiceClient disabled = this.keycloak.newClient("feed", "ddc-gateway-client");
        try {
            this.keycloak.disable(disabled);
            final List<SQLException> refusals = List.of(secretRefusal("payments_feed", "wrong-secret"),
                    secretRefusal("feed-unknown", "a-secret"), secretRefusal(disabled.clientId(), disabled.secret()));
            assertThat(refusals).allSatisfy(refusal -> assertThat(refusal.getSQLState()).isEqualTo("28P01"));
            assertThat(refusals.stream().map(refusal -> refusal.getMessage().replace("payments_feed", "CLIENT")
                    .replace("feed-unknown", "CLIENT").replace(disabled.clientId(), "CLIENT")).distinct())
                    .singleElement().asString().contains("E-DDC-81")
                    .contains("password authentication failed for user");
        } finally {
            this.keycloak.deleteClient(disabled);
        }
    }

    // [itest -> dsn~identity-provider-classifies-a-token~1]
    @Test
    void aPersonLogsInWithHerRefreshTokenThroughDdcJdbc() throws SQLException {
        final KeycloakFixture.Account person = OpenidReferenceDatabase.newTokenPerson();
        try (Connection session = DriverManager.getConnection(throughTraefik(""), login("user", person.username(),
                "refreshToken", this.keycloak.refreshToken(person.username(), person.password())))) {
            assertThat(session.isValid(5)).isTrue();
        } finally {
            this.keycloak.deleteAccount(person);
        }
    }

    private static SQLException secretRefusal(final String client, final String secret) {
        return catchThrowableOfType(SQLException.class, () -> logIn(throughTraefik("&login=client-secret"),
                login("user", client, "password", secret)));
    }

    private static void logIn(final String url, final Properties login) throws SQLException {
        try (var _ = DriverManager.getConnection(url, login)) {
            // logged in: the session closes again at once
        }
    }

    private static String throughTraefik(final String options) {
        return "jdbc:ddc://localhost:" + traefik.port() + "/" + OpenidReferenceDatabase.REFERENCE + "?sslrootcert="
                + TestCertificateAuthority.shared().caCertificate() + options;
    }

    private static Properties login(final String userKey, final String user, final String secretKey,
            final String secret) {
        final Properties login = new Properties();
        login.setProperty(userKey, user);
        login.setProperty(secretKey, secret);
        return login;
    }
}
