package net.skycomposer.sgc.gateway.bdd.writeintake.writeasynchronouslyintoabufferedschema.asynchronouswriteacceptor;

import static org.assertj.core.api.Assertions.assertThat;

import java.sql.SQLException;
import java.util.List;
import java.util.Map;

import io.cucumber.java.After;
import io.cucumber.java.en.Given;
import io.cucumber.java.en.Then;
import io.cucumber.java.en.When;
import net.skycomposer.sgc.gateway.bdd.statementintake.passstatementsthroughunchanged.statementforwarder.StatementForwarderUseCaseAcceptanceTest;
import io.micrometer.core.instrument.MeterRegistry;
import org.springframework.context.ApplicationContext;
import org.springframework.core.env.Environment;

import net.skycomposer.sgc.gateway.InstanceGroupEntryApplier;
import net.skycomposer.sgc.gateway.access.application.port.GrantCatalog;
import net.skycomposer.sgc.gateway.access.application.port.GrantSnapshots;
import net.skycomposer.sgc.gateway.bdd.statementintake.TellerDatabase;
import net.skycomposer.sgc.storage.ObjectStorage;

/**
 * The glue of {@code asynchronous-write-acceptor}: Rewind Bank's teller writes into the schema {@code transfers}
 * through the gateway's protocol connector, chooses the asynchronous mode per transaction, and reads the answers and
 * notices that PostgreSQL's driver gives it.
 */
public class AsynchronousWriteAcceptorUseCaseAcceptanceTest {
    private final AsynchronousWriteAcceptorUseCaseFixture fixture;

    private final Environment settings;
    private final ApplicationContext context;
    private long lateWaitsBefore;
    private final GrantCatalog catalog;
    private final GrantSnapshots snapshots;
    private String group;

    AsynchronousWriteAcceptorUseCaseAcceptanceTest(final StatementForwarderUseCaseAcceptanceTest forwarder,
            final MeterRegistry registry, final Environment settings, final ApplicationContext context,
            final GrantCatalog catalog, final GrantSnapshots snapshots) {
        this.fixture = new AsynchronousWriteAcceptorUseCaseFixture(forwarder.teller(), registry);
        this.catalog = catalog;
        this.snapshots = snapshots;
        this.settings = settings;
        this.context = context;
    }

    @After(order = 2)
    public void closeTheSession() throws Exception {
        this.fixture.close();
        this.fixture.restoreTheGrants(this.catalog, this.snapshots);
    }

    /** Drops the role the scenario's teller was a member of, after its schemas, which held its grants, are gone. */
    @After(order = 0)
    public void dropTheTellersGroup() throws SQLException {
        if (this.group != null) {
            try (java.sql.Connection dba = net.skycomposer.sgc.testsupport.SharedTestDatabase.asDba();
                    java.sql.Statement statement = dba.createStatement()) {
                statement.execute("DROP ROLE IF EXISTS " + this.group);
            }
            this.group = null;
        }
    }

    @Given("the DBA revoked the teller's INSERT on {string}")
    public void theDbaRevokedTheTellersInsert(final String table) throws SQLException {
        this.fixture.changeTheGrants("client-no-longer-inserts", Map.of("TABLE", table, "ROLE", TellerDatabase.ROLE));
    }

    @Given("the DBA granted INSERT on {string} to the role {string} of the teller")
    public void theDbaGrantedInsertToTheTellersRole(final String table, final String group) throws SQLException {
        dropTheTellersGroup();
        this.group = group;
        this.fixture.changeTheGrants("client-writes-through-a-role", Map.of("GROUP", group, "ROLE",
                TellerDatabase.ROLE, "TABLE", table));
    }

    @Given("the DBA enabled row-level security on {string}")
    public void theDbaEnabledRowLevelSecurity(final String table) throws SQLException {
        this.fixture.enableRowLevelSecurity(table);
    }

    @Given("the gateway refreshed its grant snapshot")
    public void theGatewayRefreshedItsGrantSnapshot() throws Exception {
        this.fixture.refreshTheGrantSnapshot(this.catalog, this.snapshots);
    }

    @Given("another installation of the gateway claimed the write log's prefix in object storage")
    public void anotherInstallationClaimedThePrefix() {
        this.fixture.letAnotherInstallationClaimThePrefix(
                this.context.getBean("writeLogInstallation", InstanceGroupEntryApplier.class),
                this.context.getBean(ObjectStorage.class));
    }

    /** Releases the apply of buffered schemas that the scenario held. */
    public void releaseTheApply() throws SQLException {
        this.fixture.releaseTheApply();
    }

    @Given("the gateway's apply of buffered schemas is held")
    public void theApplyIsHeld() throws SQLException {
        this.fixture.holdTheApply();
        this.lateWaitsBefore = this.fixture.lateWaits();
    }

    @Given("no statement declared the schema {string}")
    public void noStatementDeclaredTheSchema(final String schema) throws SQLException {
        assertThat(this.fixture.gatewaySchemas()).noneMatch(row -> row.getFirst().equals(schema)
                && !"BUFFERED".equals(row.get(1)));
    }

    @Given("the backlog of {string} holds {string} unapplied transactions")
    public void theBacklogHolds(final String schema, final String property) throws SQLException {
        this.fixture.holdTheApply();
        this.fixture.fillTheBacklog(schema, Long.parseLong(this.settings.getRequiredProperty(property)));
    }

    @When("the teller writes {string} through the gateway")
    public void theTellerWrites(final String sql) throws SQLException {
        this.fixture.send(sql);
    }

    @When("the teller writes {string} through the gateway twice")
    public void theTellerWritesTwice(final String sql) throws SQLException {
        this.fixture.send(sql, sql);
    }

    @When("the teller writes {string} and then {string} through the gateway")
    public void theTellerWritesThen(final String first, final String second) throws SQLException {
        this.fixture.send(first, second);
    }

    // [at -> scn~write-intake.asynchronous-write-acceptor-takes-a-transaction-after-a-committed-synchronous-one~1]
    @When("the teller commits a synchronous transaction {string} and then writes in one transaction {string}")
    public void theTellerCommitsASynchronousTransactionAndThenWrites(final String first, final String second)
            throws SQLException {
        this.fixture.sendInOneTransaction(List.of(first));
        this.fixture.sendInOneTransaction(List.of(second));
    }

    @Then("the commit of the second transaction answers with a notice of warning code {string} and a transaction ID")
    public void theCommitAnswersWithANotice(final String code) {
        final List<AsynchronousWriteAcceptorUseCaseFixture.Answer> answers = this.fixture.answers();
        assertThat((Throwable) answers.getLast().refusal()).isNull();
        assertThat(answers.getLast().notices()).anySatisfy(notice -> assertThat(notice).startsWith(code)
                .contains("transaction"));
    }

    @When("the teller writes in one transaction {string} and {string}")
    public void theTellerWritesInOneTransaction(final String first, final String second) throws SQLException {
        this.fixture.sendInOneTransaction(List.of(first, second));
    }

    @When("the teller writes in one transaction {string}, {string}, and {string} twice")
    public void theTellerWritesInOneTransactionTwice(final String first, final String second, final String third)
            throws SQLException {
        this.fixture.sendInOneTransaction(List.of(first, second, third));
        this.fixture.sendInOneTransaction(List.of(first, second, third));
    }

    @When("the teller prepares {string} and executes it with {string} and {string}")
    public void theTellerPreparesAndExecutes(final String sql, final String first, final String second)
            throws SQLException {
        this.fixture.prepareAndExecute(sql, first, second);
    }

    @Then("the gateway answers {string} with a notice of warning code {string} and a transaction ID")
    public void theGatewayAnswersWithANotice(final String commandTag, final String code) {
        final AsynchronousWriteAcceptorUseCaseFixture.Answer answer = this.fixture.last();
        assertThat((Throwable) answer.refusal()).as("the gateway's answer to %s", this.fixture.sent()).isNull();
        assertThat(answer.rowCount()).isEqualTo(rowCount(commandTag));
        assertThat(answer.notices()).anySatisfy(notice -> assertThat(notice).contains(code));
        assertThat(answer.transactionId()).isPresent();
    }

    // [itest -> dsn~synchronous-transaction-applied-alone~1]
    @Then("the gateway answers {string}")
    public void theGatewayAnswers(final String commandTag) {
        final AsynchronousWriteAcceptorUseCaseFixture.Answer answer = this.fixture.last();
        assertThat((Throwable) answer.refusal()).as("the gateway's answer to %s", this.fixture.sent()).isNull();
        assertThat(answer.rowCount()).isEqualTo(rowCount(commandTag));
        assertThat(answer.notices()).noneMatch(notice -> notice.contains("W-SGC-"));
    }

    @Then("the read answers {int} without a notice of warning code {string}")
    public void theReadAnswersWithoutANotice(final int value, final String code) {
        final AsynchronousWriteAcceptorUseCaseFixture.Answer answer = this.fixture.last();
        assertThat((Throwable) answer.refusal()).as("the gateway's answer to %s", this.fixture.sent()).isNull();
        assertThat(answer.value()).contains(String.valueOf(value));
        assertThat(answer.notices()).noneMatch(notice -> notice.contains(code));
    }

    @Then("the read answers {int} with a notice of warning code {string}")
    public void theReadAnswersWithANotice(final int value, final String code) {
        final AsynchronousWriteAcceptorUseCaseFixture.Answer answer = this.fixture.last();
        assertThat((Throwable) answer.refusal()).as("the gateway's answer to %s", this.fixture.sent()).isNull();
        assertThat(answer.value()).contains(String.valueOf(value));
        assertThat(answer.notices()).anySatisfy(notice -> assertThat(notice).contains(code));
    }

    @Then("the read is answered at once without a notice of warning code {string}")
    public void theReadIsAnsweredAtOnce(final String code) {
        final AsynchronousWriteAcceptorUseCaseFixture.Answer answer = this.fixture.last();
        assertThat((Throwable) answer.refusal()).as("the gateway's answer to %s", this.fixture.sent()).isNull();
        assertThat(answer.notices()).noneMatch(notice -> notice.contains(code));
        assertThat(answer.took()).isLessThan(this.settings.getRequiredProperty(
                "sgc.gateway.buffer.read-your-writes-timeout", java.time.Duration.class));
    }

    @Then("the metric {string} counted the wait")
    public void theMetricCountedTheWait(final String metric) {
        assertThat(metric).isEqualTo("sgc.gateway.buffer.read-your-writes.wait");
        assertThat(this.fixture.lateWaits()).isGreaterThan(this.lateWaitsBefore);
    }

    @Then("PostgreSQL received no statement of it from the teller's session")
    public void postgresqlReceivedNoStatementOfIt() throws SQLException {
        assertThat(this.fixture.postgresqlSawStatement(this.fixture.sent())).isFalse();
    }

    @Then("{string} lists {string} as buffered on reference {string}")
    public void showListsTheSchemaAsBuffered(final String show, final String schema, final String reference)
            throws SQLException {
        assertThat(show).isEqualTo("SHOW GATEWAY SCHEMAS");
        assertThat(this.fixture.gatewaySchemas()).contains(List.of(schema, "BUFFERED", reference));
    }

    @Then("{string} does not list {string}")
    public void showDoesNotList(final String show, final String schema) throws SQLException {
        assertThat(show).isEqualTo("SHOW GATEWAY SCHEMAS");
        assertThat(this.fixture.gatewaySchemas()).noneMatch(row -> row.getFirst().equals(schema));
    }

    @Then("the gateway refuses it with SQLSTATE {string} and error code {string}")
    public void theGatewayRefusesIt(final String sqlState, final String code) {
        assertRefused(this.fixture.last(), sqlState, code);
    }

    @Then("the gateway refuses the second with SQLSTATE {string} and error code {string}")
    public void theGatewayRefusesTheSecond(final String sqlState, final String code) {
        final List<AsynchronousWriteAcceptorUseCaseFixture.Answer> answers = this.fixture.answers();
        assertThat(answers).as("%s", answers).hasSize(2);
        assertThat((Throwable) answers.getFirst().refusal()).as("%s", answers).isNull();
        assertRefused(answers.get(1), sqlState, code);
    }

    /** @return the message of the last answer's refusal */
    public String lastRefusal() {
        return this.fixture.last().refusal().getMessage();
    }

    @Then("the refusal names error code {string}")
    public void theRefusalNames(final String code) {
        assertThat((Throwable) this.fixture.last().refusal()).hasMessageContaining(code);
    }

    @Then("the refusal names the key {string} and no transaction ID")
    public void theRefusalNamesTheKeyOnly(final String key) {
        final String message = this.fixture.last().refusal().getMessage();
        assertThat(message).contains("'" + key + "'").doesNotContain("transaction '");
        this.fixture.answers().stream().flatMap(answer -> answer.transactionId().stream())
                .forEach(first -> assertThat(message).doesNotContain(first));
    }

    @Given("the transaction of the key {string} became a dead letter with SQLSTATE {string}")
    public void theTransactionBecameADeadLetter(final String key, final String sqlState) {
        org.awaitility.Awaitility.await().atMost(java.time.Duration.ofSeconds(10))
                .until(() -> this.fixture.deadLetters(key), states -> states.equals(List.of(sqlState)));
    }

    @Then("the key {string} has one dead letter")
    public void theKeyHasOneDeadLetter(final String key) {
        org.awaitility.Awaitility.await().during(java.time.Duration.ofSeconds(1))
                .atMost(java.time.Duration.ofSeconds(3)).until(() -> this.fixture.deadLetters(key).size() == 1);
    }

    @Then("nothing was buffered")
    public void nothingWasBuffered() {
        assertThat(this.fixture.acceptedSinceSent()).isZero();
    }

    @Then("both answers carry the same transaction ID")
    public void bothAnswersCarryTheSameTransactionId() {
        final List<String> ids = this.fixture.answers().stream()
                .filter(answer -> answer.transactionId().isPresent())
                .map(answer -> answer.transactionId().orElseThrow()).toList();
        assertThat(ids).as("%s", this.fixture.answers()).hasSize(2);
        assertThat(ids.get(1)).isEqualTo(ids.getFirst());
    }

    private static void assertRefused(final AsynchronousWriteAcceptorUseCaseFixture.Answer answer,
            final String sqlState, final String code) {
        assertThat((Throwable) answer.refusal()).as("the gateway's refusal").isNotNull();
        assertThat(answer.refusal().getSQLState()).as(answer.refusal().getMessage()).isEqualTo(sqlState);
        assertThat(answer.refusal().getMessage()).contains(code);
    }

    private static int rowCount(final String commandTag) {
        final String[] parts = commandTag.split(" ");
        return Integer.parseInt(parts[parts.length - 1]);
    }
}
