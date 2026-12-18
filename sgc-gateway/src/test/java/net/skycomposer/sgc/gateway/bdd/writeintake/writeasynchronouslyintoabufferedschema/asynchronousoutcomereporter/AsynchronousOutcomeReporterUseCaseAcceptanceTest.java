package net.skycomposer.sgc.gateway.bdd.writeintake.writeasynchronouslyintoabufferedschema.asynchronousoutcomereporter;

import static org.assertj.core.api.Assertions.assertThat;

import java.sql.SQLException;
import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import io.cucumber.java.After;
import io.cucumber.java.en.Given;
import io.cucumber.java.en.Then;
import io.cucumber.java.en.When;

import net.skycomposer.sgc.gateway.access.application.port.GrantCatalog;
import net.skycomposer.sgc.gateway.access.application.port.GrantSnapshots;
import net.skycomposer.sgc.gateway.bdd.statementintake.TellerDatabase;
import net.skycomposer.sgc.gateway.bdd.statementintake.passstatementsthroughunchanged.statementforwarder.StatementForwarderUseCaseAcceptanceTest;
import net.skycomposer.sgc.gateway.bdd.writeintake.writeasynchronouslyintoabufferedschema.asynchronouswriteacceptor.AsynchronousWriteAcceptorUseCaseAcceptanceTest;

/**
 * The glue of {@code asynchronous-outcome-reporter}: Rewind Bank's teller writes asynchronously into the schema
 * {@code transfers} and asks the gateway for the outcome with {@code SHOW GATEWAY OUTCOME}, as the auditor does.
 */
public class AsynchronousOutcomeReporterUseCaseAcceptanceTest {
    private final AsynchronousOutcomeReporterUseCaseFixture fixture;
    private final AsynchronousWriteAcceptorUseCaseAcceptanceTest acceptor;
    private final GrantCatalog catalog;
    private final GrantSnapshots snapshots;
    private AsynchronousOutcomeReporterUseCaseFixture.Answer answer;

    AsynchronousOutcomeReporterUseCaseAcceptanceTest(final StatementForwarderUseCaseAcceptanceTest forwarder,
            final AsynchronousWriteAcceptorUseCaseAcceptanceTest acceptor, final GrantCatalog catalog,
            final GrantSnapshots snapshots) {
        this.fixture = new AsynchronousOutcomeReporterUseCaseFixture(forwarder.teller());
        this.acceptor = acceptor;
        this.catalog = catalog;
        this.snapshots = snapshots;
    }

    @After(order = 3)
    public void closeTheSessions() throws SQLException {
        this.fixture.close();
    }

    @Given("the teller wrote {string} through the gateway")
    public void theTellerWrote(final String sql) throws SQLException {
        this.fixture.write(List.of(sql));
    }

    @Given("the teller wrote in one transaction {string}")
    public void theTellerWroteInOneTransaction(final String sql) throws SQLException {
        this.fixture.write(List.of(sql));
    }

    @Given("the teller wrote in one transaction {string} and {string}")
    public void theTellerWroteInOneTransaction(final String first, final String second) throws SQLException {
        this.fixture.write(List.of(first, second));
    }

    @Given("the table {string} has the version guard of the user guide")
    public void theTableHasTheVersionGuard(final String table) throws Exception {
        this.fixture.createAVersionGuardedTable(table, this.catalog, this.snapshots);
    }

    @Given("the DBA inserted the account {int} with the version {int}")
    public void theDbaInsertedTheAccount(final int id, final int version) throws SQLException {
        this.fixture.insertAnAccount("transfers.account", id, version);
    }

    @Given("the auditor's role may read {string}")
    public void theAuditorMayRead(final String table) throws SQLException {
        this.fixture.createTheAuditor(Optional.of(table));
    }

    @Given("the auditor's role may not use the schema {string}")
    public void theAuditorMayNotUse(final String schema) throws SQLException {
        this.fixture.createTheAuditor(Optional.empty());
        assertThat(this.fixture.auditorMayUse(schema)).isFalse();
    }

    // [at -> scn~write-intake.asynchronous-outcome-reporter-shows-a-buffered-transaction~1]
    // [at -> scn~write-intake.asynchronous-outcome-reporter-shows-an-applied-transaction-with-its-row-counts~1]
    // [at -> scn~write-intake.asynchronous-outcome-reporter-shows-a-dead-letter-with-its-sqlstate-and-error-code~1]
    // [at -> scn~write-intake.asynchronous-outcome-reporter-shows-a-transaction-the-version-guard-refused~1]
    // [at -> scn~write-intake.asynchronous-outcome-reporter-answers-no-row-for-an-unknown-key~1]
    // [at -> scn~write-intake.asynchronous-outcome-reporter-waits-for-the-apply~1]
    @When("the teller asks for the outcome with {string}")
    public void theTellerAsks(final String sql) throws SQLException {
        this.answer = this.fixture.ask(TellerDatabase.ROLE, sql);
    }

    // [at -> scn~write-intake.asynchronous-outcome-reporter-finds-a-transaction-by-its-transaction-id~1]
    @When("the teller asks for the outcome of the transaction ID of the write with WAIT {string}")
    public void theTellerAsksForTheTransactionId(final String wait) throws SQLException {
        this.answer = this.fixture.ask(TellerDatabase.ROLE,
                "SHOW GATEWAY OUTCOME '" + this.fixture.transactionId() + "' WAIT '" + wait + "'");
    }

    // [at -> scn~write-intake.asynchronous-outcome-reporter-answers-another-role-only-by-the-transaction-id~1]
    @When("the auditor asks for the outcome with {string}")
    public void theAuditorAsks(final String sql) throws SQLException {
        this.answer = this.fixture.ask(AsynchronousOutcomeReporterUseCaseFixture.AUDITOR, sql);
    }

    // [at -> scn~write-intake.asynchronous-outcome-reporter-answers-no-row-for-a-schema-the-role-may-not-use~1]
    @When("the auditor asks for the outcome of the transaction ID of the write")
    public void theAuditorAsksForTheTransactionId() throws SQLException {
        this.answer = this.fixture.ask(AsynchronousOutcomeReporterUseCaseFixture.AUDITOR,
                "SHOW GATEWAY OUTCOME '" + this.fixture.transactionId() + "'");
    }

    @Then("the gateway answers one row with the schema {string}, the state {string}, and the transaction ID of the write")
    public void theGatewayAnswersOneRow(final String schema, final String state) {
        assertThat((Throwable) this.answer.refusal()).isNull();
        assertThat(this.answer.rows()).singleElement().satisfies(row -> {
            assertThat(row).containsEntry("schema", schema);
            assertThat(row).containsEntry("state", state);
            assertThat(row).containsEntry("transaction_id", this.fixture.transactionId());
            assertThat(Long.parseLong(row.get("position"))).isPositive();
        });
    }

    @Then("the row has no row counts, no SQLSTATE, and no error code")
    public void theRowHasNoDetails() {
        final Map<String, String> row = this.answer.rows().getFirst();
        assertThat(row.get("row_counts")).isNull();
        assertThat(row.get("sqlstate")).isNull();
        assertThat(row.get("error_code")).isNull();
    }

    @Then("the row counts are {string}")
    public void theRowCountsAre(final String rowCounts) {
        final Map<String, String> row = this.answer.rows().getFirst();
        assertThat(row).containsEntry("row_counts", rowCounts);
        assertThat(row.get("sqlstate")).isNull();
        assertThat(row.get("error_code")).isNull();
    }

    @Then("the row has the SQLSTATE {string} and the error code {string}")
    public void theRowHasTheSqlState(final String sqlState, final String errorCode) {
        final Map<String, String> row = this.answer.rows().getFirst();
        assertThat(row).containsEntry("sqlstate", sqlState);
        assertThat(row).containsEntry("error_code", errorCode);
        assertThat(row.get("row_counts")).isNull();
    }

    @Then("no column of the row holds the database's message")
    public void noColumnHoldsTheMessage() {
        assertThat(this.answer.rows().getFirst().values()).allSatisfy(value -> assertThat(String.valueOf(value))
                .doesNotContain("duplicate").doesNotContain("violates").doesNotContain("transfer_pkey"));
    }

    @Then("the gateway answers no row")
    public void theGatewayAnswersNoRow() {
        assertThat((Throwable) this.answer.refusal()).isNull();
        assertThat(this.answer.rows()).isEmpty();
    }

    @Then("the auditor gets one row for the transaction ID of the write")
    public void theAuditorGetsOneRow() throws SQLException {
        final AsynchronousOutcomeReporterUseCaseFixture.Answer byId = this.fixture.ask(
                AsynchronousOutcomeReporterUseCaseFixture.AUDITOR,
                "SHOW GATEWAY OUTCOME '" + this.fixture.transactionId() + "'");
        assertThat((Throwable) byId.refusal()).isNull();
        assertThat(byId.rows()).singleElement()
                .satisfies(row -> assertThat(row).containsEntry("transaction_id", this.fixture.transactionId()));
    }

    @Then("the gateway answers after about {int} second one row with the state {string}")
    public void theGatewayAnswersAfterAbout(final int seconds, final String state) {
        assertThat((Throwable) this.answer.refusal()).isNull();
        assertThat(this.answer.took()).isBetween(Duration.ofSeconds(seconds).minusMillis(100),
                Duration.ofSeconds(seconds).plusSeconds(2));
        assertThat(this.answer.rows()).singleElement().satisfies(row -> assertThat(row).containsEntry("state", state));
    }

    @Then("once the gateway's apply is released, {string} answers the state {string} before {int} seconds")
    public void onceTheApplyIsReleased(final String sql, final String state, final int seconds) throws SQLException {
        this.acceptor.releaseTheApply();
        final AsynchronousOutcomeReporterUseCaseFixture.Answer released = this.fixture.ask(TellerDatabase.ROLE, sql);
        assertThat((Throwable) released.refusal()).isNull();
        assertThat(released.took()).isLessThan(Duration.ofSeconds(seconds));
        assertThat(released.rows()).singleElement()
                .satisfies(row -> assertThat(row).containsEntry("state", state));
    }
}
