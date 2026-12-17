package net.skycomposer.sgc.gateway;

import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;

import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.ResultSet;
import java.sql.Statement;
import java.time.Duration;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.availability.ApplicationAvailability;
import org.springframework.boot.availability.ReadinessState;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;

import net.skycomposer.sgc.testsupport.SharedTestDatabase;

/**
 * The smoke test: the gateway starts against the shared PostgreSQL container, migrates its configuration schema,
 * reports that it accepts traffic, and passes a protocol session through to the container.
 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
class GatewayApplicationIT {

    @Autowired
    private ApplicationAvailability availability;

    @Autowired
    private JdbcTemplate jdbc;

    @LocalServerPort
    private int port;

    @Value("${sgc.gateway.instance-group.election-timeout:1s}")
    private Duration electionTimeout;

    @DynamicPropertySource
    static void configurationDatabase(final DynamicPropertyRegistry registry) {
        TestConfigurationDatabase.register(registry);
        TestProtocolConnector.register(registry);
        // shorter than the protocol's idle timeout, so a session that outlives it keeps its own
        registry.add("server.jetty.connection-idle-timeout", () -> "1s");
    }

    // [itest -> dsn~wire-protocol-through-plugin~1]
    @Test
    void passesAProtocolSessionThroughToTheReferenceWithTheClientsOwnLogin() throws Exception {
        final var database = SharedTestDatabase.container();
        try (Connection connection = DriverManager.getConnection(TestProtocolConnector.jdbcUrl("rewind-bank", ""),
                database.getUsername(), database.getPassword()); Statement statement = connection.createStatement();
                ResultSet session = statement.executeQuery("SELECT current_user, current_database()")) {
            assertThat(session.next()).isTrue();
            assertThat(session.getString(1)).isEqualTo(database.getUsername());
            assertThat(session.getString(2)).isEqualTo(database.getDatabaseName());
        }
    }

    // [itest -> dsn~wire-protocol-through-plugin~1]
    @Test
    void keepsAnIdleProtocolSessionOpenPastTheHttpIdleTimeout() throws Exception {
        final var database = SharedTestDatabase.container();
        try (Connection connection = DriverManager.getConnection(TestProtocolConnector.jdbcUrl("rewind-bank", ""),
                database.getUsername(), database.getPassword()); Statement statement = connection.createStatement()) {
            await().pollDelay(Duration.ofSeconds(2)).atMost(Duration.ofSeconds(4)).untilAsserted(() -> {
                try (ResultSet session = statement.executeQuery("SELECT current_user")) {
                    assertThat(session.next()).isTrue();
                    assertThat(session.getString(1)).isEqualTo(database.getUsername());
                }
            });
        }
    }

    @Test
    void startsMigratesAndAcceptsTraffic() {
        assertThat(availability.getReadinessState()).isEqualTo(ReadinessState.ACCEPTING_TRAFFIC);
        assertThat(jdbc.queryForObject("SELECT count(*) FROM sgc.flyway_schema_history WHERE success", Integer.class))
                .isPositive();
    }

    // [itest -> dsn~background-jobs-through-registrars~1]
    @Test
    void listsTheBackgroundJobsAndKeepsLivenessUp() throws Exception {
        try (HttpClient client = HttpClient.newHttpClient()) {
            final HttpResponse<String> jobs = client.send(
                    HttpRequest.newBuilder(URI.create("http://localhost:" + port + "/actuator/jobs")).build(),
                    HttpResponse.BodyHandlers.ofString());
            assertThat(jobs.statusCode()).isEqualTo(200);
            assertThat(jobs.body()).contains("\"scheduler-heartbeat\"", "\"record-purge\"", "\"LEADER\"");
            final HttpResponse<String> liveness = client.send(HttpRequest
                    .newBuilder(URI.create("http://localhost:" + port + "/actuator/health/liveness")).build(),
                    HttpResponse.BodyHandlers.ofString());
            assertThat(liveness.statusCode()).isEqualTo(200);
            assertThat(liveness.body()).contains("UP");
        }
    }

    // [itest -> dsn~openapi-from-javadoc~1]
    @Test
    void publishesTheOpenApiDocumentWithTheProblemDetailsSchema() throws Exception {
        try (HttpClient client = HttpClient.newHttpClient()) {
            final HttpResponse<String> response = sendRetryingAResetStreamOnce(client,
                    HttpRequest.newBuilder(URI.create("http://localhost:" + port + "/v3/api-docs")).build());
            assertThat(response.statusCode()).isEqualTo(200);
            assertThat(response.body()).contains("\"openapi\"", "SQL Gateway Composer Gateway API",
                    "\"ProblemDetail\"");
        }
    }

    // [itest -> dsn~web-server-jetty-behind-traefik~1]
    @Test
    void answersReadinessOverCleartextHttp2() throws Exception {
        try (HttpClient client = HttpClient.newBuilder().version(HttpClient.Version.HTTP_2).build()) {
            final HttpRequest readiness = HttpRequest
                    .newBuilder(URI.create("http://localhost:" + port + "/actuator/health/readiness")).build();
            // readiness waits for the instance group's leader: at most one election, plus 5 s for a loaded machine
            final Duration bound = electionTimeout.plusSeconds(5);
            final HttpResponse<String> response = await().atMost(bound).pollInterval(Duration.ofMillis(100))
                    .until(() -> sendRetryingAResetStreamOnce(client, readiness), answer -> answer.statusCode() != 503);
            assertThat(response.statusCode()).as(response.body()).isEqualTo(200);
            assertThat(response.version()).isEqualTo(HttpClient.Version.HTTP_2);
            assertThat(response.body()).contains("UP");
            // the demo's gateway lists its providers in readiness (ADR-151)
            assertThat(response.body()).contains("\"databaseProviders\"", "\"providers\":[\"postgresql\"]");
        }
    }

    /**
     * Sends a request and sends it once more when the server reset its HTTP/2 stream, which a loaded machine does now
     * and then; a second reset is the test's failure.
     */
    private static HttpResponse<String> sendRetryingAResetStreamOnce(final HttpClient client,
            final HttpRequest request) throws IOException, InterruptedException {
        try {
            return client.send(request, HttpResponse.BodyHandlers.ofString());
        } catch (final IOException reset) {
            if (reset.getMessage() == null || !reset.getMessage().contains("RST_STREAM")) {
                throw reset;
            }
            return client.send(request, HttpResponse.BodyHandlers.ofString());
        }
    }
}
