package net.skycomposer.sgc.gateway.writeintake.domain;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Duration;
import java.util.Optional;

import io.cucumber.java.en.Given;
import io.cucumber.java.en.Then;
import io.cucumber.java.en.When;

/** The rules of {@link OutcomeReport} ({@code dom~outcome-report~1}), on domain objects and without Spring. */
public class OutcomeReportDomainAcceptanceTest {
    private Duration longest;
    private String asked;
    private Optional<Duration> wait;

    @Given("the longest wait is {int} seconds")
    public void theLongestWaitIs(final int seconds) {
        this.longest = Duration.ofSeconds(seconds);
    }

    // [at -> scn~domain-outcome-report_reads-a-wait-up-to-the-longest~1]
    // [at -> scn~domain-outcome-report_refuses-a-wait-that-is-no-interval~1]
    @When("the client asks to wait {string}")
    public void theClientAsksToWait(final String wait) {
        this.asked = wait;
        this.wait = OutcomeReport.wait(wait, this.longest);
    }

    @Then("the gateway waits {long} milliseconds")
    public void theGatewayWaits(final long millis) {
        assertThat(this.wait).contains(Duration.ofMillis(millis));
    }

    @Then("the wait is refused with SQLSTATE {string} and error code {string}")
    public void theWaitIsRefused(final String sqlState, final String errorCode) {
        assertThat(this.wait).isEmpty();
        final OutcomeReport.Refused refused = OutcomeReport.invalidWait(this.asked);
        assertThat(refused.sqlState()).isEqualTo(sqlState);
        assertThat(refused.message()).startsWith(errorCode + ":").contains(this.asked);
    }
}
