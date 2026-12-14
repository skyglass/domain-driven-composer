package io.github.skyglass.ddc.gateway.access;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.SQLException;
import java.sql.Statement;
import java.time.Duration;
import java.time.Instant;
import java.util.Map;

import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;

import io.github.skyglass.ddc.gateway.TestConfigurationDatabase;
import io.github.skyglass.ddc.gateway.TestProtocolConnector;
import io.github.skyglass.ddc.testsupport.KeycloakFixture;

/**
 * The scenarios of {@code client-authorizer} against the real Keycloak and PostgreSQL 18 (ADR-145): Keycloak admits a
 * client only while its account is enabled and holds {@code ddc-gateway-client}, and PostgreSQL's grants decide the
 * rest. Each instance checks its open password sessions every second here.
 */
@Tag("Slow")
@Tag("Keycloak")
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT, properties = "ddc.gateway.protocol.admission-interval=PT1S")
class ClientAuthorizationThroughTheGatewayIT {
    private static final int PORT = TestProtocolConnector.freePort();
    private final KeycloakFixture keycloak = KeycloakFixture.shared();

    @DynamicPropertySource
    static void gateway(final DynamicPropertyRegistry registry) {
        TestConfigurationDatabase.register(registry);
        TestProtocolConnector.register(registry, PORT);
        OpenidReferenceDatabase.register(registry);
    }

    // [itest -> dsn~postgresql-authorizes-keycloak-admits~1]
    @Test
    void benIsAdmittedAndPostgresqlRefusesHisWriteWithoutAGrant() throws SQLException {
        try (Connection session = connect("ben", OpenidReferenceDatabase.BEN_PASSWORD);
                Statement statement = session.createStatement()) {
            assertThat(TokenLoginThroughTheGatewayIT.currentUser(statement)).isEqualTo("ben");
            assertThatThrownBy(() -> statement.executeUpdate("INSERT INTO granted VALUES (1)"))
                    .isInstanceOfSatisfying(SQLException.class, refusal -> assertThat(refusal.getSQLState())
                            .isEqualTo("42501"));
        }
    }

    // [itest -> dsn~postgresql-authorizes-keycloak-admits~1]
    @Test
    void refusesThePasswordLoginOfAnAccountWithoutTheRoleAsAWrongPassword() {
        final KeycloakFixture.Account person = OpenidReferenceDatabase.newPasswordPerson();
        try {
            assertThatThrownBy(() -> connect(person.username(), person.password()).close())
                    .isInstanceOfSatisfying(SQLException.class, refusal -> {
                        assertThat(refusal.getSQLState()).isEqualTo("28P01");
                        assertThat(refusal.getMessage()).contains("E-DDC-74").doesNotContain("ddc-gateway-client ");
                    });
        } finally {
            this.keycloak.deleteAccount(person);
        }
    }

    // [itest -> dsn~postgresql-authorizes-keycloak-admits~1]
    @Test
    void refusesTheTokenOfAnAccountWithoutTheRole() {
        final KeycloakFixture.Account person = this.keycloak.newAccount("noaccess");
        try {
            final String token = KeycloakFixture.field(this.keycloak.requestToken(Map.of("grant_type", "password",
                    "client_id", "ddc-console", "username", person.username(), "password", person.password(), "scope",
                    OpenidReferenceDatabase.DATABASE_SCOPE), null), "access_token");
            assertThatThrownBy(() -> connect("bank_app", token).close())
                    .isInstanceOfSatisfying(SQLException.class, refusal -> assertThat(refusal.getMessage())
                            .contains("E-DDC-34"));
        } finally {
            this.keycloak.deleteAccount(person);
        }
    }

    // [itest -> dsn~postgresql-authorizes-keycloak-admits~1]
    @Test
    void endsTheOpenPasswordSessionOfAnAccountTheAdministratorDisabled() throws Exception {
        final KeycloakFixture.Account person = OpenidReferenceDatabase.newPasswordPerson("ddc-gateway-client");
        try (Connection session = connect(person.username(), person.password());
                Statement statement = session.createStatement()) {
            statement.executeQuery("SELECT count(*) FROM granted").close();
            this.keycloak.disable(person);
            final Instant deadline = Instant.now().plus(Duration.ofSeconds(20));
            SQLException ended = null;
            while (ended == null && Instant.now().isBefore(deadline)) {
                try {
                    statement.executeQuery("SELECT 1").close();
                    java.util.concurrent.locks.LockSupport.parkNanos(Duration.ofMillis(200).toNanos());
                } catch (final SQLException exception) {
                    ended = exception;
                }
            }
            assertThat((Throwable) ended).isNotNull().hasMessageContaining("E-DDC-76")
                    .hasMessageContaining("ddc-gateway-client");
            assertThatThrownBy(() -> connect(person.username(), person.password()).close())
                    .isInstanceOfSatisfying(SQLException.class, refusal -> assertThat(refusal.getSQLState())
                            .isEqualTo("28P01"));
        } finally {
            this.keycloak.deleteAccount(person);
        }
    }

    private static Connection connect(final String role, final String password) throws SQLException {
        return DriverManager.getConnection(TestProtocolConnector.jdbcUrl(PORT, OpenidReferenceDatabase.REFERENCE, ""),
                TokenLoginThroughTheGatewayIT.login(role, password));
    }
}
