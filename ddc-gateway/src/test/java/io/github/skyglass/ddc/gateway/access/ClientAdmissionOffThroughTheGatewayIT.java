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
import io.github.skyglass.ddc.testsupport.KeycloakFixture;

/**
 * {@code ddc.gateway.protocol.admission=none}: the gateway admits every login PostgreSQL accepts, also of an account
 * without {@code ddc-gateway-client}, against the real Keycloak and PostgreSQL 18 (ADR-145).
 */
@Tag("Slow")
@Tag("Keycloak")
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT, properties = "ddc.gateway.protocol.admission=none")
class ClientAdmissionOffThroughTheGatewayIT {
    private static final int PORT = TestProtocolConnector.freePort();

    @DynamicPropertySource
    static void gateway(final DynamicPropertyRegistry registry) {
        TestConfigurationDatabase.register(registry);
        TestProtocolConnector.register(registry, PORT);
        OpenidReferenceDatabase.register(registry);
    }

    // [itest -> dsn~postgresql-authorizes-keycloak-admits~1]
    @Test
    void admitsAPasswordLoginOfAnAccountWithoutTheRole() throws SQLException {
        final KeycloakFixture.Account person = OpenidReferenceDatabase.newPasswordPerson();
        try (Connection session = DriverManager.getConnection(TestProtocolConnector.jdbcUrl(PORT,
                OpenidReferenceDatabase.REFERENCE, ""), TokenLoginThroughTheGatewayIT.login(person.username(),
                        person.password()));
                Statement statement = session.createStatement()) {
            assertThat(TokenLoginThroughTheGatewayIT.currentUser(statement)).isEqualTo(person.username());
        } finally {
            KeycloakFixture.shared().deleteAccount(person);
        }
    }
}
