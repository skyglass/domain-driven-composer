package io.github.skyglass.ddc.gateway.access.domain;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

import io.cucumber.java.en.Given;
import io.cucumber.java.en.Then;
import io.cucumber.java.en.When;

/** The rules of {@link RepeatedRefusals}, on the domain class alone (ADR-41). */
public class RepeatedRefusalsDomainAcceptanceTest {
    private static final Instant START = Instant.parse("2026-12-14T12:00:00Z");

    private RepeatedRefusals refusals;
    private final List<Integer> alerts = new ArrayList<>();

    @Given("refusals are counted up to {int} within {int} seconds")
    public void refusalsAreCounted(final int threshold, final int seconds) {
        this.refusals = new RepeatedRefusals(threshold, Duration.ofSeconds(seconds));
    }

    // [at -> scn~domain-repeated-refusals_alerts-once-at-the-threshold~1]
    // [at -> scn~domain-repeated-refusals_forgets-old-refusals~1]
    // [at -> scn~domain-repeated-refusals_alerts-again-after-the-window~1]
    // [at -> scn~domain-repeated-refusals_counts-each-client-alone~1]
    @When("^client \"([^\"]*)\" is refused at seconds? ([0-9, ]+)$")
    public void clientIsRefusedAt(final String client, final String seconds) {
        for (final int second : numbers(seconds)) {
            if (this.refusals.refused(client, START.plusSeconds(second))) {
                this.alerts.add(second);
            }
        }
    }

    @Then("^the alert is raised at seconds? ([0-9, ]+?)(?: only)?$")
    public void theAlertIsRaisedAt(final String seconds) {
        assertThat(this.alerts).containsExactlyElementsOf(numbers(seconds));
    }

    @Then("no alert is raised")
    public void noAlertIsRaised() {
        assertThat(this.alerts).isEmpty();
    }

    private static List<Integer> numbers(final String text) {
        return Arrays.stream(text.split(",")).map(String::strip).map(Integer::valueOf).toList();
    }
}
