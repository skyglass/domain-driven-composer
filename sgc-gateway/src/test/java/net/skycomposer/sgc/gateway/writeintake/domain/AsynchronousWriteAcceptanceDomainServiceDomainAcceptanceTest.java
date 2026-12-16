package net.skycomposer.sgc.gateway.writeintake.domain;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.Optional;
import java.util.Set;

import io.cucumber.java.en.Given;
import io.cucumber.java.en.Then;
import io.cucumber.java.en.When;
import net.skycomposer.sgc.database.spi.StatementAnalysis;
import net.skycomposer.sgc.database.spi.StatementKind;
import net.skycomposer.sgc.database.spi.StructureReferences;

/**
 * The rules of {@link AsynchronousWriteAcceptanceDomainService} ({@code dom~asynchronous-write-acceptance~1}), on
 * domain objects and without Spring.
 */
public class AsynchronousWriteAcceptanceDomainServiceDomainAcceptanceTest {
    private final AsynchronousWriteAcceptanceDomainService acceptance = new AsynchronousWriteAcceptanceDomainService();
    private StatementAnalysis analysis;
    private Optional<IntakeRefusal> refusal;

    // [at -> scn~domain-asynchronous-write-acceptance-domain-service_takes-a-plain-write~1]
    @Given("the grammar finds a plain write")
    public void theGrammarFindsAPlainWrite() {
        this.analysis = new StatementAnalysis(StatementKind.WRITE, Set.of(), StructureReferences.none(), true);
    }

    // [at -> scn~domain-asynchronous-write-acceptance-domain-service_refuses-any-other-form~1]
    @Given("the grammar finds a statement of kind {string} that is no plain write")
    public void theGrammarFindsNoPlainWrite(final String kind) {
        this.analysis = new StatementAnalysis(StatementKind.valueOf(kind), Set.of(), StructureReferences.none(), false);
    }

    @When("the write is offered asynchronously")
    public void theWriteIsOffered() {
        this.refusal = this.acceptance.refusal(this.analysis);
    }

    // [at -> scn~domain-asynchronous-write-acceptance-domain-service_refuses-past-the-backlog-limit~1]
    @When("a transaction into {string} is offered while its backlog holds {long} of at most {long} transactions")
    public void aTransactionIsOfferedWithItsBacklog(final String schema, final long backlog, final long limit) {
        this.refusal = this.acceptance.backlogRefusal(schema, backlog, limit);
    }

    @Then("the backlog takes it")
    public void theBacklogTakesIt() {
        assertThat(this.refusal).isEmpty();
    }

    @Then("the backlog refuses it with SQLSTATE {string} and error code {string}")
    public void theBacklogRefusesIt(final String sqlState, final String code) {
        assertThat(this.refusal).hasValueSatisfying(refused -> {
            assertThat(refused.sqlState()).isEqualTo(sqlState);
            assertThat(refused.message()).startsWith(code + ":").contains("Retry");
        });
    }

    @Then("the write is taken asynchronously")
    public void itIsTaken() {
        assertThat(this.refusal).isEmpty();
    }

    @Then("the write is refused asynchronously with SQLSTATE {string} and error code {string}")
    public void itIsRefused(final String sqlState, final String code) {
        assertThat(this.refusal).hasValueSatisfying(refused -> {
            assertThat(refused.sqlState()).isEqualTo(sqlState);
            assertThat(refused.message()).startsWith(code + ":").contains("synchronously");
        });
    }
}
