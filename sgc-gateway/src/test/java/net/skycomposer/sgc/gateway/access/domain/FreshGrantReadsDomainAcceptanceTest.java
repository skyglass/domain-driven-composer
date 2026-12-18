package net.skycomposer.sgc.gateway.access.domain;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

import io.cucumber.java.en.Given;
import io.cucumber.java.en.Then;
import io.cucumber.java.en.When;

/** The rules of {@link FreshGrantReads}, on the domain class alone (ADR-41). */
public class FreshGrantReadsDomainAcceptanceTest {
    private static final Instant START = Instant.parse("2026-12-18T12:00:00Z");

    private FreshGrantReads reads;
    private final List<Integer> started = new ArrayList<>();

    @Given("fresh grant reads at most once per {int} milliseconds")
    public void freshGrantReadsAtMostOncePer(final int milliseconds) {
        this.reads = new FreshGrantReads(Duration.ofMillis(milliseconds));
    }

    // [at -> scn~domain-fresh-grant-reads_reads-a-schema-once-per-interval~1]
    // [at -> scn~domain-fresh-grant-reads_reads-again-after-the-interval~1]
    // [at -> scn~domain-fresh-grant-reads_bounds-each-schema-alone~1]
    @When("^schema \"([^\"]*)\" asks for a read at milliseconds? ([0-9, ]+)$")
    public void schemaAsksForARead(final String schema, final String milliseconds) {
        for (final int millisecond : numbers(milliseconds)) {
            if (this.reads.mayRead("rewind-bank", schema, START.plusMillis(millisecond))) {
                this.started.add(millisecond);
            }
        }
    }

    @Then("^a read starts at milliseconds? ([0-9, ]+?)(?: only)?$")
    public void aReadStartsAt(final String milliseconds) {
        assertThat(this.started).containsExactlyElementsOf(numbers(milliseconds));
    }

    private static List<Integer> numbers(final String text) {
        return Arrays.stream(text.split(",")).map(String::strip).map(Integer::valueOf).toList();
    }
}
