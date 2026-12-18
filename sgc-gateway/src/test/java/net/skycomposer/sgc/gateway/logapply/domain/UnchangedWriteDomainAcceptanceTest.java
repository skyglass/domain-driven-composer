package net.skycomposer.sgc.gateway.logapply.domain;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import java.util.Optional;

import io.cucumber.java.en.Given;
import io.cucumber.java.en.Then;
import io.cucumber.java.en.When;

/** The rules of {@link UnchangedWrite} ({@code dom~unchanged-write~1}), on domain objects and without Spring. */
public class UnchangedWriteDomainAcceptanceTest {
    private String transactionId;
    private String key;
    private String schema;
    private boolean applied;
    private Optional<UnchangedWrite> unchanged;

    @Given("the asynchronous transaction {string} with the idempotency key {string} of schema {string} was applied")
    public void theTransactionWasApplied(final String transactionId, final String key, final String schema) {
        this.transactionId = transactionId;
        this.key = key;
        this.schema = schema;
        this.applied = true;
    }

    @Given("the asynchronous transaction {string} with the idempotency key {string} of schema {string} became a dead letter")
    public void theTransactionBecameADeadLetter(final String transactionId, final String key, final String schema) {
        theTransactionWasApplied(transactionId, key, schema);
        this.applied = false;
    }

    // [at -> scn~domain-unchanged-write_names-the-statements-that-changed-no-row~1]
    // [at -> scn~domain-unchanged-write_ignores-a-transaction-that-changed-rows~1]
    @When("its statements changed {long} and {long} rows")
    public void itsStatementsChanged(final long first, final long second) {
        this.unchanged = UnchangedWrite.of(this.schema, this.transactionId, Optional.of(this.key), this.applied,
                List.of(first, second));
    }

    // [at -> scn~domain-unchanged-write_ignores-a-dead-letter~1]
    @When("none of its statements changed a row")
    public void noneOfItsStatementsChanged() {
        this.unchanged = UnchangedWrite.of(this.schema, this.transactionId, Optional.of(this.key), this.applied,
                List.of(0L, 0L));
    }

    @Then("it is an unchanged write with warning code {string} naming {string}, {string}, {string}, and the statement {int}")
    public void itIsAnUnchangedWrite(final String code, final String transactionId, final String key,
            final String schema, final int statement) {
        assertThat(this.unchanged).hasValueSatisfying(write -> {
            assertThat(write.unchangedStatements()).containsExactly(statement);
            assertThat(write.warning()).startsWith(code + ":").contains("'" + transactionId + "'", "'" + key + "'",
                    "'" + schema + "'", "[" + statement + "]");
        });
    }

    @Then("it is no unchanged write")
    public void itIsNoUnchangedWrite() {
        assertThat(this.unchanged).isEmpty();
    }
}
