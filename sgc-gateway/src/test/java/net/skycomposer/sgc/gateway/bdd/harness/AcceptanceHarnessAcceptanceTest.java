package net.skycomposer.sgc.gateway.bdd.harness;

import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.jdbc.core.JdbcTemplate;

import io.cucumber.java.en.Given;
import io.cucumber.java.en.Then;
import io.cucumber.java.en.When;

/** The glue of {@code acceptance-harness.feature}: proves that the harness reaches the running application. */
public class AcceptanceHarnessAcceptanceTest {

    @Autowired
    private JdbcTemplate jdbc;

    @LocalServerPort
    private int port;

    @Value("${sgc.gateway.instance-group.election-timeout:1s}")
    private Duration electionTimeout;

    private HttpResponse<String> response;

    @Given("the configuration database is migrated")
    public void theConfigurationDatabaseIsMigrated() {
        assertThat(jdbc.queryForObject("SELECT count(*) FROM sgc.flyway_schema_history WHERE success", Integer.class))
                .isPositive();
    }

    // [at -> scn~acceptance-harness.run-a-scenario-against-the-application~1]
    @When("the health endpoint is requested")
    public void theHealthEndpointIsRequested() {
        // health waits for the instance group's leader: at most one election, plus 5 s for a loaded machine
        try (HttpClient client = HttpClient.newHttpClient()) {
            final HttpRequest health = HttpRequest.newBuilder(URI.create("http://localhost:" + port
                    + "/actuator/health")).build();
            response = await().atMost(electionTimeout.plusSeconds(5)).pollInterval(Duration.ofMillis(100))
                    .until(() -> client.send(health, HttpResponse.BodyHandlers.ofString()),
                            answer -> answer.statusCode() != 503);
        }
    }

    @Then("the application reports status {string}")
    public void theApplicationReportsStatus(final String status) {
        assertThat(response.statusCode()).as(response.body()).isEqualTo(200);
        assertThat(response.body()).contains("\"status\":\"" + status + "\"");
    }
}
