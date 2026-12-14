package io.github.skyglass.ddc.gateway.access;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.catchThrowableOfType;
import static org.awaitility.Awaitility.await;

import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.time.Duration;
import java.time.Instant;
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
import io.github.skyglass.ddc.testsupport.KeycloakFixture;
import io.github.skyglass.ddc.testsupport.SharedTestDatabase;

/**
 * Token logins end to end: a client of the PostgreSQL JDBC driver logs in through the gateway's protocol connector with
 * the real Keycloak's token as its password, and PostgreSQL 18 with its OpenID validator authenticates it, maps its
 * subject to its role, and its grants decide (ADR-58, ADR-61, ADR-164).
 */
@Tag("Slow")
@Tag("Keycloak")
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
class TokenLoginThroughTheGatewayIT {
    private static final int PORT = TestProtocolConnector.freePort();
    private final KeycloakFixture keycloak = KeycloakFixture.shared();

    @DynamicPropertySource
    static void gateway(final DynamicPropertyRegistry registry) {
        TestConfigurationDatabase.register(registry);
        TestProtocolConnector.register(registry, PORT);
        OpenidReferenceDatabase.register(registry);
    }

    // [itest -> dsn~forwarded-client-login~1]
    // [itest -> dsn~pluggable-openid-provider~1]
    @Test
    void aTokenGivenAsThePasswordRunsAsTheClientsRoleWithItsGrants() throws SQLException {
        try (Connection session = logIn("bank_app", tokenWithTheScope("bank-app"));
                Statement statement = session.createStatement()) {
            assertThat(currentUser(statement)).isEqualTo("bank_app");
            statement.executeQuery("SELECT count(*) FROM granted").close();
            assertThat(catchThrowableOfType(SQLException.class,
                    () -> statement.executeQuery("SELECT count(*) FROM withheld")).getSQLState()).isEqualTo("42501");
            try (ResultSet members = statement.executeQuery("SELECT count(*) FROM pg_auth_members m JOIN pg_roles r "
                    + "ON r.oid = m.roleid WHERE r.rolname IN ('bank_app', 'payments_feed') AND m.member <> "
                    + "(SELECT oid FROM pg_roles WHERE rolname = '" + SharedTestDatabase.DBA + "')")) {
                members.next();
                assertThat(members.getInt(1)).as("no gateway user is a member of a client role").isZero();
            }
        }
    }

    // [itest -> dsn~pluggable-openid-provider~1]
    @Test
    void theGatewayRefusesAnExpiredTokenBeforeTheDatabaseSeesIt() {
        final SQLException refusal = catchThrowableOfType(SQLException.class, () -> logIn("bank_app",
                signed(this.keycloak.subjectOf("service-account-bank-app"), Instant.now().getEpochSecond() - 60)));
        assertThat(refusal.getSQLState()).isEqualTo("28000");
        assertThat(refusal.getMessage()).contains("E-DDC-34").contains("scope ddc-database");
    }

    // [itest -> dsn~forwarded-client-login~1]
    @Test
    void theDatabaseRefusesATokenWithoutTheScopeAndAnUnmappedSubject() {
        for (final String token : new String[] { this.keycloak.clientToken("bank-app"),
                signed(UUID.randomUUID().toString(), Instant.now().getEpochSecond() + 300) }) {
            final SQLException refusal = catchThrowableOfType(SQLException.class, () -> logIn("bank_app", token));
            assertThat(refusal.getSQLState()).isEqualTo("28000");
            assertThat(refusal.getMessage()).contains("E-PG-8").contains("pg_ident.conf");
        }
    }

    // [itest -> dsn~forwarded-client-login~1]
    @Test
    void aPasswordLoginRelaysScramWithChannelBinding() throws SQLException {
        try (Connection session = DriverManager.getConnection(TestProtocolConnector.jdbcUrl(PORT,
                OpenidReferenceDatabase.REFERENCE, "&channelBinding=require"), login("ben",
                        OpenidReferenceDatabase.BEN_PASSWORD)); Statement statement = session.createStatement()) {
            assertThat(currentUser(statement)).isEqualTo("ben");
        }
    }

    // [itest -> dsn~gateway-ends-token-sessions~1]
    @Test
    void theGatewayEndsTheSessionWhenItsTokenExpires() throws Exception {
        try (Connection session = logIn("bank_app", signed(this.keycloak.subjectOf("service-account-bank-app"),
                Instant.now().getEpochSecond() + 4)); Statement statement = session.createStatement()) {
            assertThat(currentUser(statement)).isEqualTo("bank_app");
            await().atMost(Duration.ofSeconds(15)).untilAsserted(() -> {
                final SQLException ended = catchThrowableOfType(SQLException.class, () -> currentUser(statement));
                assertThat((Throwable) ended).isNotNull();
                assertThat(ended.getSQLState()).startsWith("08");
                assertThat(ended.getMessage()).contains("E-DDC-35");
            });
        }
    }

    // [itest -> dsn~identity-provider-classifies-a-token~1]
    @Test
    void aPersonLogsInWithHerRefreshTokenAsHerOwnRole() throws SQLException {
        final KeycloakFixture.Account person = OpenidReferenceDatabase.newTokenPerson();
        try (Connection session = logIn(person.username(), this.keycloak.refreshToken(person.username(),
                person.password())); Statement statement = session.createStatement()) {
            assertThat(currentUser(statement)).isEqualTo(person.username());
            statement.executeQuery("SELECT count(*) FROM granted").close();
        } finally {
            this.keycloak.deleteAccount(person);
        }
    }

    // [itest -> dsn~gateway-ends-token-sessions~1]
    @Test
    void renewsARefreshTokenSessionAndEndsItWhenThePersonLogsOut() throws SQLException {
        final KeycloakFixture.ServiceClient tool = this.keycloak.newPublicClient("tool", Duration.ofSeconds(10));
        final KeycloakFixture.Account person = OpenidReferenceDatabase.newTokenPerson();
        try (Connection session = logIn(person.username(), this.keycloak.refreshToken(tool.clientId(),
                person.username(), person.password())); Statement statement = session.createStatement()) {
            // a statement every second past the first renewal, 5 seconds in
            await().during(Duration.ofSeconds(12)).atMost(Duration.ofSeconds(14)).pollInterval(Duration.ofSeconds(1))
                    .until(() -> person.username().equals(currentUser(statement)));
            this.keycloak.logOut(person);
            await().atMost(Duration.ofSeconds(15)).untilAsserted(() -> {
                final SQLException ended = catchThrowableOfType(SQLException.class, () -> currentUser(statement));
                assertThat((Throwable) ended).isNotNull();
                assertThat(ended.getSQLState()).startsWith("08");
                assertThat(ended.getMessage()).contains("E-DDC-83").contains("new refresh token");
            });
        } finally {
            this.keycloak.deleteAccount(person);
            this.keycloak.deleteClient(tool);
        }
    }

    private String tokenWithTheScope(final String client) {
        return KeycloakFixture.field(this.keycloak.requestToken(Map.of("grant_type", "client_credentials",
                "client_id", client, "client_secret", KeycloakFixture.clientSecret(client), "scope",
                OpenidReferenceDatabase.DATABASE_SCOPE), null), "access_token");
    }

    private String signed(final String subject, final long expiry) {
        return this.keycloak.signedToken(("{\"iss\":\"%s\",\"sub\":\"%s\",\"aud\":\"account\",\"azp\":\"bank-app\","
                + "\"scope\":\"%s\",\"realm_access\":{\"roles\":[\"ddc-gateway-client\"]},\"iat\":%d,"
                + "\"exp\":%d}").formatted(KeycloakFixture.issuer(), subject,
                        OpenidReferenceDatabase.DATABASE_SCOPE, expiry - 300, expiry));
    }

    private static Connection logIn(final String role, final String token) throws SQLException {
        return DriverManager.getConnection(TestProtocolConnector.jdbcUrl(PORT, OpenidReferenceDatabase.REFERENCE, ""),
                login(role, token));
    }

    static Properties login(final String role, final String password) {
        final Properties login = new Properties();
        login.setProperty("user", role);
        login.setProperty("password", password);
        return login;
    }

    static String currentUser(final Statement statement) throws SQLException {
        try (ResultSet user = statement.executeQuery("SELECT current_user")) {
            user.next();
            return user.getString(1);
        }
    }
}
