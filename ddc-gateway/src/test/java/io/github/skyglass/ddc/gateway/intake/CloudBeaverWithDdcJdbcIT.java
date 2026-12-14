package io.github.skyglass.ddc.gateway.intake;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;

import io.github.skyglass.ddc.gateway.CloudBeaver;
import io.github.skyglass.ddc.gateway.TestConfigurationDatabase;
import io.github.skyglass.ddc.gateway.TestProtocolConnector;
import io.github.skyglass.ddc.gateway.TraefikTcpEntryPoint;
import io.github.skyglass.ddc.gateway.access.OpenidReferenceDatabase;
import io.github.skyglass.ddc.testsupport.KeycloakFixture;

/**
 * CloudBeaver Community Edition with ddc-jdbc through its plugin (ADR-199), reaching the gateway through Traefik by
 * the user guide's template: Ben logs in with his PostgreSQL password, walks the navigator to his table, reads it into
 * the grid, and adds a row from the grid; the bank's application logs in with its pasted token and runs a query; a
 * wrong password shows the gateway's refusal with what to check.
 */
@Tag("Slow")
@Tag("ReverseProxy") // Traefik and CloudBeaver of its own, beside the shared Keycloak (ADR-35)
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
class CloudBeaverWithDdcJdbcIT {
    private static final int PROTOCOL_PORT = TestProtocolConnector.freePort();
    private static final int WEBSOCKET_PORT = TestProtocolConnector.freePort();
    private static final int ENTRY_POINT = 8765;
    private static TraefikTcpEntryPoint traefik;
    private static CloudBeaver cloudBeaver;

    @DynamicPropertySource
    static void gateway(final DynamicPropertyRegistry registry) {
        TestConfigurationDatabase.register(registry);
        TestProtocolConnector.register(registry, PROTOCOL_PORT);
        OpenidReferenceDatabase.register(registry);
        registry.add("ddc.gateway.ws.port", () -> WEBSOCKET_PORT);
    }

    @BeforeAll
    static void start() {
        OpenidReferenceDatabase.queryAsDba("""
                create table if not exists ben.accounts (id integer primary key, owner text not null);
                alter table ben.accounts owner to ben;
                """);
        traefik = new TraefikTcpEntryPoint(List.of(new TraefikTcpEntryPoint.EntryPoint("websocket", ENTRY_POINT,
                List.of(WEBSOCKET_PORT))), true);
        cloudBeaver = new CloudBeaver();
    }

    @AfterAll
    static void stop() {
        if (cloudBeaver != null) {
            cloudBeaver.close();
        }
        if (traefik != null) {
            traefik.close();
        }
    }

    // [itest -> dsn~cloudbeaver-plugin-of-ddc-jdbc~1]
    @Test
    void benWalksToHisTableReadsItInTheGridAndAddsARowWithHisPassword() {
        final String connection = cloudBeaver.createConnection("Ben", template(""), "ben",
                OpenidReferenceDatabase.BEN_PASSWORD);
        assertThat(cloudBeaver.connect(connection)).isEmpty();
        final String accounts = cloudBeaver.findNode(connection, "accounts").orElseThrow();
        final String editor = cloudBeaver.openEditor(connection);
        final CloudBeaver.Grid grid = cloudBeaver.open(connection, editor, accounts);
        assertThat(grid.columns()).containsExactly("id", "owner");
        cloudBeaver.addRow(grid, List.of(7, "Ben"));
        assertThat(cloudBeaver.execute(connection, editor, "SELECT owner FROM ben.accounts WHERE id = 7").rows())
                .containsExactly(List.of("Ben"));
    }

    // [itest -> dsn~cloudbeaver-plugin-of-ddc-jdbc~1]
    @Test
    void theBanksApplicationRunsAQueryWithItsPastedToken() {
        final String connection = cloudBeaver.createConnection("Bank app", template("&login=token"), "bank_app",
                tokenWithTheDatabaseScope());
        assertThat(cloudBeaver.connect(connection)).isEmpty();
        final CloudBeaver.Grid grid = cloudBeaver.execute(connection, cloudBeaver.openEditor(connection),
                "SELECT current_user");
        assertThat(grid.rows()).containsExactly(List.of("bank_app"));
    }

    // [itest -> dsn~cloudbeaver-plugin-of-ddc-jdbc~1]
    @Test
    void aWrongPasswordShowsTheGatewaysRefusalWithWhatToCheck() {
        final String connection = cloudBeaver.createConnection("Ben, mistyped", template(""), "ben", "mistyped-7");
        assertThat(cloudBeaver.connect(connection)).hasValueSatisfying(shown -> assertThat(shown)
                .contains("E-DDC-58", "role 'ben'", "Check the user name and the password").doesNotContain("mistyped-7"));
    }

    /** The user guide's template, with the gateway's name on the network and its CA in the container. */
    private static String template(final String options) {
        return "jdbc:ddc://" + TraefikTcpEntryPoint.NETWORK_ALIAS + ":" + ENTRY_POINT + "/"
                + OpenidReferenceDatabase.REFERENCE + "?provider=postgresql&sslrootcert=" + CloudBeaver.CA_CERTIFICATE
                + options;
    }

    private static String tokenWithTheDatabaseScope() {
        return KeycloakFixture.field(KeycloakFixture.shared().requestToken(Map.of("grant_type", "client_credentials",
                "client_id", "bank-app", "client_secret", KeycloakFixture.clientSecret("bank-app"), "scope",
                OpenidReferenceDatabase.DATABASE_SCOPE), null), "access_token");
    }
}
