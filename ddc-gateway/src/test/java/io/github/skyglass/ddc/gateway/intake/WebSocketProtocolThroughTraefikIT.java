package io.github.skyglass.ddc.gateway.intake;

import static org.assertj.core.api.Assertions.assertThat;

import java.nio.file.Path;
import java.util.Map;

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
import io.github.skyglass.ddc.gateway.access.OpenidReferenceDatabase;
import io.github.skyglass.ddc.gateway.intake.internal.adapter.websocket.NeutralProtocolClient;
import io.github.skyglass.ddc.testsupport.KeycloakFixture;
import io.github.skyglass.ddc.testsupport.TestCertificateAuthority;
import tools.jackson.databind.JsonNode;

/**
 * The gateway's WebSocket protocol through a Traefik TCP entry point of its own with TLS passed through (ADR-152),
 * end to end: a client logs in with a database password and with the real Keycloak's token, runs a statement as its
 * own role and reads only what its grants allow, and a web page's handshake is refused (ADR-185).
 */
@Tag("Slow")
@Tag("ReverseProxy") // Traefik of its own, beside the shared Keycloak (ADR-35)
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
class WebSocketProtocolThroughTraefikIT {
    private static final int PROTOCOL_PORT = TestProtocolConnector.freePort();
    private static final int WEBSOCKET_PORT = TestProtocolConnector.freePort();
    private static final Path CA = TestCertificateAuthority.gateways().caCertificate();
    private static TraefikTcpEntryPoint traefik;

    @DynamicPropertySource
    static void gateway(final DynamicPropertyRegistry registry) {
        TestConfigurationDatabase.register(registry);
        TestProtocolConnector.register(registry, PROTOCOL_PORT, TestCertificateAuthority.gateways());
        OpenidReferenceDatabase.register(registry);
        registry.add("ddc.gateway.ws.port", () -> WEBSOCKET_PORT);
    }

    @BeforeAll
    static void start() {
        traefik = new TraefikTcpEntryPoint("websocket", 8765, WEBSOCKET_PORT);
    }

    @AfterAll
    static void stop() {
        if (traefik != null) {
            traefik.close();
        }
    }

    // [itest -> dsn~database-neutral-protocol-over-websocket~1]
    @Test
    void aClientLogsInThroughTraefikWithAPasswordAndAToken() {
        assertThat(currentUser(Map.of("user", "ben", "password", OpenidReferenceDatabase.BEN_PASSWORD)))
                .isEqualTo("ben");
        assertThat(currentUser(Map.of("user", "bank_app", "accessToken", tokenWithTheDatabaseScope("bank-app"))))
                .isEqualTo("bank_app");
    }

    // [itest -> dsn~database-neutral-protocol-over-websocket~1]
    @Test
    void theTokensRoleReadsWhatItsGrantsAllowAndNothingElse() {
        try (NeutralProtocolClient client = NeutralProtocolClient.connect(traefik.port(), CA)) {
            assertThat(client.request(login(Map.of("user", "bank_app", "accessToken",
                    tokenWithTheDatabaseScope("bank-app")))).path("status").asString()).isEqualTo("ok");
            final JsonNode granted = client.request(Map.of("command", "execute", "sqlText",
                    "SELECT count(*) FROM granted"));
            assertThat(granted.path("status").asString()).as(granted.toString()).isEqualTo("ok");
            final JsonNode withheld = client.request(Map.of("command", "execute", "sqlText",
                    "SELECT count(*) FROM withheld"));
            assertThat(withheld.path("exception").path("sqlState").asString()).as(withheld.toString())
                    .isEqualTo("42501");
        }
    }

    // [itest -> dsn~websocket-handshake-refuses-browser-origins~1]
    @Test
    void aWebPagesHandshakeIsRefusedThroughTraefik() {
        final NeutralProtocolClient.Handshake handshake = NeutralProtocolClient.handshake(traefik.port(),
                "https://evil.example", CA);
        assertThat(handshake.status()).isEqualTo(403);
        assertThat(handshake.body()).contains("E-DDC-50");
    }

    private static String currentUser(final Map<String, Object> credentials) {
        try (NeutralProtocolClient client = NeutralProtocolClient.connect(traefik.port(), CA)) {
            final JsonNode loggedIn = client.request(login(credentials));
            assertThat(loggedIn.path("status").asString()).as(loggedIn.toString()).isEqualTo("ok");
            final JsonNode answer = client.request(Map.of("command", "execute", "sqlText", "SELECT current_user"));
            assertThat(answer.path("status").asString()).as(answer.toString()).isEqualTo("ok");
            return answer.path("responseData").path("resultSet").path("rows").path(0).path(0).asString();
        }
    }

    private static Map<String, Object> login(final Map<String, Object> credentials) {
        final Map<String, Object> login = new java.util.HashMap<>(credentials);
        login.put("command", "login");
        login.put("protocolVersion", 1);
        login.put("database", OpenidReferenceDatabase.REFERENCE);
        return login;
    }

    private static String tokenWithTheDatabaseScope(final String client) {
        return KeycloakFixture.field(KeycloakFixture.shared().requestToken(Map.of("grant_type", "client_credentials",
                "client_id", client, "client_secret", KeycloakFixture.clientSecret(client), "scope",
                OpenidReferenceDatabase.DATABASE_SCOPE), null), "access_token");
    }
}
