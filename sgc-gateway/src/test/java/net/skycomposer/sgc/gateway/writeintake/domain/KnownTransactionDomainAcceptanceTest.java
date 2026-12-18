package net.skycomposer.sgc.gateway.writeintake.domain;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.Optional;
import java.util.Set;

import io.cucumber.java.en.Given;
import io.cucumber.java.en.Then;
import io.cucumber.java.en.When;

/** The rules of {@link KnownTransaction} ({@code dom~known-transaction~1}), on domain objects and without Spring. */
public class KnownTransactionDomainAcceptanceTest {
    private KnownTransaction transaction;
    private boolean sees;

    @Given("the teller wrote the transaction {string} with the key {string} into {string}")
    public void theTellerWroteTheTransaction(final String transactionId, final String key, final String schema) {
        this.transaction = new KnownTransaction("rewind-bank", schema, 7, transactionId, Optional.of(key),
                Optional.of("teller"));
    }

    @Given("the transaction {string} with the key {string} into {string} was logged without its role")
    public void theTransactionWasLoggedWithoutItsRole(final String transactionId, final String key,
            final String schema) {
        this.transaction = new KnownTransaction("rewind-bank", schema, 7, transactionId, Optional.of(key),
                Optional.empty());
    }

    // [at -> scn~domain-known-transaction_shows-a-transaction-by-its-id-to-any-role-that-may-use-the-schema~1]
    // [at -> scn~domain-known-transaction_shows-a-transaction-by-its-key-only-to-the-role-that-wrote-it~1]
    // [at -> scn~domain-known-transaction_shows-a-transaction-logged-without-its-role-only-by-its-id~1]
    @When("the role {string} that may use {string} asks for {string}")
    public void theRoleAsks(final String role, final String usable, final String asked) {
        assertThat(this.transaction.answers(asked)).isTrue();
        this.sees = this.transaction.visibleTo(asked, role, Set.of(usable));
    }

    @Then("it sees the transaction: {word}")
    public void itSeesTheTransaction(final String sees) {
        assertThat(this.sees).isEqualTo("yes".equals(sees));
    }
}
