package net.skycomposer.sgc.gateway.intake.domain;

import static org.assertj.core.api.Assertions.assertThat;

import io.cucumber.java.en.Then;
import io.cucumber.java.en.When;

/**
 * The rules of {@link WriteModeMarker} ({@code dom~write-mode-marker~1}), on domain objects and without Spring.
 */
public class WriteModeMarkerDomainAcceptanceTest {
    private WriteModeMarker.Reading reading;

    // [at -> scn~domain-write-mode-marker_reads-the-mode-of-a-leading-comment~1]
    // [at -> scn~domain-write-mode-marker_reads-the-idempotency-key~1]
    // [at -> scn~domain-write-mode-marker_finds-no-marker-elsewhere~1]
    // [at -> scn~domain-write-mode-marker_refuses-a-marker-it-cannot-read~1]
    // [at -> scn~domain-write-mode-marker_reads-the-producer-and-the-deadline~1]
    @When("the marker of {string} is read")
    public void theMarkerIsRead(final String statement) {
        this.reading = WriteModeMarker.read(statement);
    }

    @Then("the write mode is {string} without an idempotency key")
    public void theWriteModeIsWithoutAKey(final String mode) {
        assertThat(this.reading.refusal()).isEmpty();
        assertThat(this.reading.marker()).contains(new WriteModeMarker(WriteMode.valueOf(mode),
                java.util.Optional.empty()));
    }

    @Then("the write mode is {string} with the idempotency key {string}")
    public void theWriteModeIsWithTheKey(final String mode, final String key) {
        assertThat(this.reading.marker().map(WriteModeMarker::mode)).contains(WriteMode.valueOf(mode));
        assertThat(this.reading.marker().flatMap(WriteModeMarker::idempotencyKey)).contains(key);
    }

    @Then("the producer is {string} with the epoch {long} and the sequence number {long}")
    public void theProducerIs(final String producer, final long epoch, final long sequence) {
        assertThat(this.reading.marker().flatMap(WriteModeMarker::producer))
                .contains(new WriteModeMarker.Producer(producer, epoch, sequence));
    }

    @Then("the deadline is {int} seconds")
    public void theDeadlineIs(final int seconds) {
        assertThat(this.reading.marker().flatMap(WriteModeMarker::deadline))
                .contains(java.time.Duration.ofSeconds(seconds));
    }

    @Then("the statement has no marker")
    public void theStatementHasNoMarker() {
        assertThat(this.reading.marker()).isEmpty();
        assertThat(this.reading.refusal()).isEmpty();
    }

    @Then("the marker is refused with SQLSTATE {string} and error code {string}")
    public void itIsRefused(final String sqlState, final String code) {
        assertThat(sqlState).isEqualTo(WriteModeMarker.UNREADABLE);
        assertThat(this.reading.refusal()).hasValueSatisfying(refusal -> assertThat(refusal).startsWith(code));
    }
}
