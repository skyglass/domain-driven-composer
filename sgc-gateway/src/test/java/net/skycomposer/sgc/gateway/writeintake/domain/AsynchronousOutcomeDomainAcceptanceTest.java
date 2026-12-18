package net.skycomposer.sgc.gateway.writeintake.domain;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.Arrays;
import java.util.List;
import java.util.Optional;

import io.cucumber.java.en.Given;
import io.cucumber.java.en.Then;
import io.cucumber.java.en.When;

/** The rules of {@link AsynchronousOutcome} ({@code dom~asynchronous-outcome~1}), on domain objects and without Spring. */
public class AsynchronousOutcomeDomainAcceptanceTest {
    private KnownTransaction transaction;
    private AsynchronousOutcome outcome;

    @Given("the transaction {string} at the position {long}")
    public void theTransactionAtThePosition(final String transactionId, final long position) {
        this.transaction = new KnownTransaction("rewind-bank", "transfers", position, transactionId, Optional.empty(),
                Optional.of("teller"));
    }

    // [at -> scn~domain-asynchronous-outcome_is-buffered-until-its-log-is-applied-up-to-it~1]
    // [at -> scn~domain-asynchronous-outcome_is-applied-without-row-counts-once-its-record-is-gone~1]
    @When("its log is applied up to the position {long} and nothing is recorded of it")
    public void nothingIsRecorded(final long applied) {
        this.outcome = AsynchronousOutcome.of(this.transaction, applied, Optional.empty());
    }

    // [at -> scn~domain-asynchronous-outcome_is-applied-with-its-row-counts~1]
    @When("its log is applied up to the position {long} and its row counts {string} are recorded")
    public void itsRowCountsAreRecorded(final long applied, final String rowCounts) {
        this.outcome = AsynchronousOutcome.of(this.transaction, applied, Optional.of(new RecordedOutcome(
                Arrays.stream(rowCounts.split(",")).map(Long::valueOf).toList(), Optional.empty())));
    }

    // [at -> scn~domain-asynchronous-outcome_is-a-dead-letter-with-its-sqlstate-and-error-code~1]
    @When("its log is applied up to the position {long} and its SQLSTATE {string} is recorded")
    public void itsSqlStateIsRecorded(final long applied, final String sqlState) {
        this.outcome = AsynchronousOutcome.of(this.transaction, applied,
                Optional.of(new RecordedOutcome(List.of(), Optional.of(sqlState))));
    }

    @Then("its state is {string} without row counts, SQLSTATE, or error code")
    public void itsStateIsWithoutDetails(final String state) {
        assertThat(this.outcome.state().text()).isEqualTo(state);
        assertThat(this.outcome.rowCounts()).isEmpty();
        assertThat(this.outcome.sqlState()).isEmpty();
        assertThat(this.outcome.errorCode()).isEmpty();
    }

    @Then("its state is {string} with the row counts {string}")
    public void itsStateIsWithRowCounts(final String state, final String rowCounts) {
        assertThat(this.outcome.state().text()).isEqualTo(state);
        assertThat(this.outcome.rowCounts()).isEqualTo(Arrays.stream(rowCounts.split(",")).map(Long::valueOf).toList());
        assertThat(this.outcome.sqlState()).isEmpty();
    }

    @Then("its state is {string} with the SQLSTATE {string} and the error code {string}")
    public void itsStateIsADeadLetter(final String state, final String sqlState, final String errorCode) {
        assertThat(this.outcome.state().text()).isEqualTo(state);
        assertThat(this.outcome.sqlState()).contains(sqlState);
        assertThat(this.outcome.errorCode()).contains(errorCode);
        assertThat(this.outcome.rowCounts()).isEmpty();
    }
}
