package net.skycomposer.sgc.gateway.bdd.logapply.applybufferedwritesinbatches.bufferedbatchapplier;

import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;

import java.sql.SQLException;
import java.time.Duration;
import java.util.List;
import java.util.stream.IntStream;

import net.skycomposer.sgc.gateway.TestProtocolConnector;
import io.cucumber.java.After;
import io.cucumber.java.PendingException;
import io.cucumber.java.en.Given;
import io.cucumber.java.en.Then;
import io.cucumber.java.en.When;
import net.skycomposer.sgc.gateway.bdd.BufferedWriteSteps;
import net.skycomposer.sgc.gateway.bdd.statementintake.passstatementsthroughunchanged.statementforwarder.StatementForwarderUseCaseAcceptanceTest;
import io.micrometer.core.instrument.MeterRegistry;

/**
 * The glue of {@code buffered-batch-applier}: the teller's asynchronous deposits through the gateway, which the
 * leader applies to {@code rewind-bank} in batches with the gateway's apply login.
 */
public class BufferedBatchApplierUseCaseAcceptanceTest {
    private static final Duration APPLIED_WITHIN = Duration.ofSeconds(10);
    private static final int FIRST_DEPOSIT = 1_000;
    private static final String TRANSFERS = "transfers.transfer";

    private final BufferedBatchApplierUseCaseFixture fixture;

    BufferedBatchApplierUseCaseAcceptanceTest(final StatementForwarderUseCaseAcceptanceTest forwarder,
            final MeterRegistry registry) {
        this.fixture = new BufferedBatchApplierUseCaseFixture(forwarder.teller(), registry);
    }

    @After(order = 2)
    public void closeTheSession() throws SQLException {
        this.fixture.close();
    }

    @Given("the DBA inserted the row {int} into {string} directly")
    public void theDbaInsertedTheRowDirectly(final int id, final String table) throws SQLException {
        BufferedBatchApplierUseCaseFixture.insertDirectly(id, table);
    }

    @Given("the applier stops before it applies")
    public void theApplierStops() {
        throw new PendingException("missing boundary: a gateway restart inside a scenario; BufferedWritesApplyOnceIT "
                + "(Slow) proves it on the instance group and PostgreSQL");
    }

    @When("the teller sends {int} asynchronous deposits through the gateway")
    public void theTellerSendsDeposits(final int count) throws SQLException {
        this.fixture.deposit(IntStream.range(FIRST_DEPOSIT, FIRST_DEPOSIT + count).boxed().toList());
    }

    @When("the teller sends asynchronous deposits {int}, {int}, and {int} through the gateway")
    public void theTellerSendsThreeDeposits(final int first, final int second, final int third)
            throws SQLException {
        this.fixture.deposit(List.of(first, second, third));
    }

    @When("the teller sends an asynchronous deposit through the gateway")
    public void theTellerSendsADeposit() throws SQLException {
        BufferedBatchApplierUseCaseFixture.recordWhoWrites(TRANSFERS);
        this.fixture.deposit(List.of(FIRST_DEPOSIT));
    }

    @When("the teller sends an asynchronous deposit through the gateway and the gateway restarts")
    public void theTellerSendsADepositAndTheGatewayRestarts() {
        throw new PendingException("missing boundary: a gateway restart inside a scenario; BufferedWritesApplyOnceIT "
                + "(Slow) proves it on the instance group and PostgreSQL");
    }

    @When("two instances take {int} asynchronous deposits each at the same time")
    public void twoInstancesTakeDeposits(final int each) {
        throw new PendingException("missing boundary: a second gateway instance inside a scenario, for " + each
                + " deposits each; BufferedWritesApplyOnceIT (Slow) proves it on three instance-group peers");
    }

    @Then("every deposit is in {string} once the gateway applied the log")
    public void everyDepositIsIn(final String table) {
        await().atMost(APPLIED_WITHIN).untilAsserted(() -> assertThat(this.fixture.sent())
                .allSatisfy(id -> assertThat(BufferedWriteSteps.rows(table, id)).isEqualTo(1)));
    }

    @Then("{string} committed fewer than {int} transactions for them")
    public void theReferenceCommittedFewerTransactions(final String reference, final int transactions) {
        assertThat(reference).isEqualTo("rewind-bank");
        assertThat(this.fixture.batchesSinceSent()).isPositive().isLessThan(transactions);
    }

    @Then("the deposits were applied in the order of the log")
    public void theDepositsWereAppliedInTheOrderOfTheLog() throws SQLException {
        assertThat(BufferedBatchApplierUseCaseFixture.applyingTransactions("transfers.transfer", this.fixture.sent()))
                .isSorted();
    }

    @Then("the deposits {int} and {int} are in {string} once the gateway applied the log")
    public void theDepositsAreIn(final int first, final int second, final String table) {
        await().atMost(APPLIED_WITHIN).untilAsserted(() -> assertThat(List.of(first, second))
                .allSatisfy(id -> assertThat(BufferedWriteSteps.rows(table, id)).isEqualTo(1)));
    }

    @Then("the deposit {int} is a dead letter with SQLSTATE {string}")
    public void theDepositIsADeadLetter(final int id, final String sqlState) {
        await().atMost(APPLIED_WITHIN).untilAsserted(() -> assertThat(BufferedBatchApplierUseCaseFixture
                .deadLetterState(id)).contains(sqlState));
    }

    @Then("the teller's next statement in the session gets a notice of warning code {string} naming it")
    public void theNextStatementGetsANotice(final String code) throws SQLException, InterruptedException {
        // the leader announces the dead letter through the instance group after its commit
        List<String> notices = this.fixture.noticesOfTheNextStatement();
        for (int attempt = 0; notices.isEmpty() && attempt < 100; ++attempt) {
            Thread.sleep(100);
            notices = this.fixture.noticesOfTheNextStatement();
        }
        assertThat(notices).anySatisfy(notice -> assertThat(notice).contains(code));
    }

    @Then("{string} saw it written by the apply login, without SET ROLE")
    public void theReferenceSawItWrittenByTheApplyLogin(final String reference) {
        assertThat(reference).isEqualTo("rewind-bank");
        await().atMost(APPLIED_WITHIN).untilAsserted(() -> assertThat(BufferedBatchApplierUseCaseFixture.writerOf(
                TRANSFERS, FIRST_DEPOSIT)).as("the acting role and the session's login").containsExactly(
                        TestProtocolConnector.APPLY_USER, TestProtocolConnector.APPLY_USER));
    }

    @Then("the deposit is in {string} once, after the gateway applied the log")
    public void theDepositIsInOnceAfterTheRestart(final String table) {
        throw new PendingException("missing boundary: a restart of the gateway inside a scenario (Slow), for "
                + table);
    }

    @Then("all {int} deposits are in {string} once the gateway applied the log, each once")
    public void allDepositsAreIn(final int count, final String table) {
        throw new PendingException("missing boundary: a second gateway instance inside a scenario (Slow), for "
                + count + " deposits in " + table);
    }
}
