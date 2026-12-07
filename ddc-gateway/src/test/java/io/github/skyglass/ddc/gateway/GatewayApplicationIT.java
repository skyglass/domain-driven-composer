package io.github.skyglass.ddc.gateway;

import static org.assertj.core.api.Assertions.assertThat;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;

import io.github.skyglass.ddc.testsupport.SharedTestDatabase;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.availability.ApplicationAvailability;
import org.springframework.boot.availability.ReadinessState;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;

/**
 * The smoke test: the gateway starts against the shared PostgreSQL container, migrates its configuration schema, and
 * reports that it accepts traffic.
 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
class GatewayApplicationIT {

    @Autowired
    private ApplicationAvailability availability;

    @Autowired
    private JdbcTemplate jdbc;

    @LocalServerPort
    private int port;

    @DynamicPropertySource
    static void configurationDatabase(final DynamicPropertyRegistry registry) {
        final var database = SharedTestDatabase.container();
        registry.add("spring.datasource.url", database::getJdbcUrl);
        registry.add("spring.datasource.username", database::getUsername);
        registry.add("spring.datasource.password", database::getPassword);
    }

    @Test
    void startsMigratesAndAcceptsTraffic() {
        assertThat(availability.getReadinessState()).isEqualTo(ReadinessState.ACCEPTING_TRAFFIC);
        assertThat(jdbc.queryForObject("SELECT count(*) FROM ddc.flyway_schema_history WHERE success", Integer.class))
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
            final HttpResponse<String> response = client.send(
                    HttpRequest.newBuilder(URI.create("http://localhost:" + port + "/v3/api-docs")).build(),
                    HttpResponse.BodyHandlers.ofString());
            assertThat(response.statusCode()).isEqualTo(200);
            assertThat(response.body()).contains("\"openapi\"", "Domain-Driven Composer Gateway API",
                    "\"ProblemDetail\"");
        }
    }

    // [itest -> dsn~web-server-jetty-behind-traefik~1]
    @Test
    void answersReadinessOverCleartextHttp2() throws Exception {
        try (HttpClient client = HttpClient.newBuilder().version(HttpClient.Version.HTTP_2).build()) {
            final HttpResponse<String> response = client.send(HttpRequest
                    .newBuilder(URI.create("http://localhost:" + port + "/actuator/health/readiness")).build(),
                    HttpResponse.BodyHandlers.ofString());
            assertThat(response.statusCode()).isEqualTo(200);
            assertThat(response.version()).isEqualTo(HttpClient.Version.HTTP_2);
            assertThat(response.body()).contains("UP");
        }
    }
}
