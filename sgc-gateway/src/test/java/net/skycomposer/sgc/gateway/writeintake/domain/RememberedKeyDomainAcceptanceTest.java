package net.skycomposer.sgc.gateway.writeintake.domain;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

import io.cucumber.java.en.Given;
import io.cucumber.java.en.Then;
import io.cucumber.java.en.When;

/**
 * The rules of {@link RememberedKey} and {@link AsynchronousTransaction#digest()} ({@code dom~remembered-key~1}), on
 * domain objects and without Spring.
 */
public class RememberedKeyDomainAcceptanceTest {
    private static final AsynchronousTransaction FIRST = transaction("INSERT INTO transfer (id) VALUES ($1)", "7",
            "transfers", "teller");

    private RememberedKey remembered;
    private String key;
    private final List<Optional<IntakeRefusal>> answers = new ArrayList<>();
    private final List<AsynchronousTransaction> taken = new ArrayList<>();

    private static AsynchronousTransaction transaction(final String sql, final String value, final String searchPath,
            final String role) {
        return new AsynchronousTransaction("rewind-bank", "transfers",
                List.of(new AsynchronousTransaction.Write(sql, List.of(value))), Optional.of("pay-1"), searchPath, role);
    }

    // [at -> scn~domain-remembered-key_answers-the-same-transaction-as-a-resend~1]
    // [at -> scn~domain-remembered-key_refuses-another-transaction~1]
    @Given("the log remembers the key {string} for the transaction {string} of the teller")
    public void theLogRemembersTheKey(final String key, final String transactionId) {
        this.key = key;
        this.remembered = new RememberedKey(transactionId, Optional.of(FIRST.digest()));
    }

    // [at -> scn~domain-remembered-key_answers-a-key-remembered-without-a-digest-as-a-resend~1]
    @Given("the log remembers the key {string} for the transaction {string} without a digest")
    public void theLogRemembersTheKeyWithoutADigest(final String key, final String transactionId) {
        this.key = key;
        this.remembered = new RememberedKey(transactionId, Optional.empty());
    }

    @When("the teller sends the same transaction with the key {string}")
    public void theTellerSendsTheSameTransaction(final String key) {
        offer(key, transaction("INSERT INTO transfer (id) VALUES ($1)", "7", "transfers", "teller"));
    }

    @When("the transaction is sent again with {word} {word} and the key {string}")
    public void theTransactionIsSentAgainWith(final String another, final String difference, final String key) {
        assertThat(another).isEqualTo("another");
        offer(key, switch (difference) {
            case "statement" -> transaction("INSERT INTO transfer (id, amount) VALUES ($1, 0)", "7", "transfers",
                    "teller");
            case "value" -> transaction("INSERT INTO transfer (id) VALUES ($1)", "8", "transfers", "teller");
            case "role" -> transaction("INSERT INTO transfer (id) VALUES ($1)", "7", "transfers", "auditor");
            default -> throw new IllegalArgumentException(difference);
        });
    }

    @When("the transaction is sent again with another search path and the key {string}")
    public void theTransactionIsSentAgainWithAnotherSearchPath(final String key) {
        offer(key, transaction("INSERT INTO transfer (id) VALUES ($1)", "7", "public", "teller"));
    }

    private void offer(final String offeredKey, final AsynchronousTransaction transaction) {
        assertThat(offeredKey).isEqualTo(this.key);
        this.answers.add(this.remembered.refusal(offeredKey, "transfers", Optional.of(transaction.digest())));
    }

    @Then("it is a resend of {string}")
    public void itIsAResendOf(final String transactionId) {
        assertThat(this.answers).containsExactly(Optional.empty());
        assertThat(this.remembered.transactionId()).isEqualTo(transactionId);
    }

    @Then("it is refused with SQLSTATE {string} and error code {string}, naming {string} and not {string}")
    public void itIsRefused(final String sqlState, final String code, final String key, final String transactionId) {
        assertThat(this.answers).singleElement().satisfies(answer -> assertThat(answer).hasValueSatisfying(refusal -> {
            assertThat(refusal.sqlState()).isEqualTo(sqlState);
            assertThat(refusal.message()).startsWith(code + ":").contains("'" + key + "'")
                    .doesNotContain(transactionId);
        }));
    }

    // [at -> scn~domain-remembered-key_keeps-the-key-for-the-first-transaction~1]
    @Given("two instances took two different transactions with the key {string} at the same moment")
    public void twoInstancesTookTwoTransactions(final String key) {
        this.key = key;
        this.taken.add(FIRST);
        this.taken.add(transaction("INSERT INTO transfer (id) VALUES ($1)", "8", "transfers", "teller"));
    }

    @When("the instance group commits them in its order")
    public void theInstanceGroupCommitsThem() {
        for (final AsynchronousTransaction transaction : this.taken) {
            if (this.remembered == null) {
                this.remembered = new RememberedKey("t-" + this.answers.size(), Optional.of(transaction.digest()));
                this.answers.add(Optional.empty());
            } else {
                this.answers.add(this.remembered.refusal(this.key, "transfers", Optional.of(transaction.digest())));
            }
        }
    }

    @Then("the first is accepted and the second is refused with SQLSTATE {string} and error code {string}")
    public void theFirstIsAcceptedAndTheSecondRefused(final String sqlState, final String code) {
        assertThat(this.answers).hasSize(2);
        assertThat(this.answers.getFirst()).isEmpty();
        assertThat(this.answers.get(1)).hasValueSatisfying(refusal -> {
            assertThat(refusal.sqlState()).isEqualTo(sqlState);
            assertThat(refusal.message()).startsWith(code + ":");
        });
    }
}
