package io.github.skyglass.ddc.gateway.bdd.harness;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;

import org.springframework.beans.factory.annotation.Autowired;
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

    private HttpResponse<String> response;

    @Given("the configuration database is migrated")
    public void theConfigurationDatabaseIsMigrated() {
        assertThat(jdbc.queryForObject("SELECT count(*) FROM ddc.flyway_schema_history WHERE success", Integer.class))
                .isPositive();
    }

    // [at -> scn~acceptance-harness.run-a-scenario-against-the-application~1]
    @When("the health endpoint is requested")
    public void theHealthEndpointIsRequested() throws IOException, InterruptedException {
        try (HttpClient client = HttpClient.newHttpClient()) {
            response = client.send(HttpRequest.newBuilder(URI.create("http://localhost:" + port + "/actuator/health"))
                    .build(), HttpResponse.BodyHandlers.ofString());
        }
    }

    @Then("the application reports status {string}")
    public void theApplicationReportsStatus(final String status) {
        assertThat(response.statusCode()).isEqualTo(200);
        assertThat(response.body()).contains("\"status\":\"" + status + "\"");
    }
}
