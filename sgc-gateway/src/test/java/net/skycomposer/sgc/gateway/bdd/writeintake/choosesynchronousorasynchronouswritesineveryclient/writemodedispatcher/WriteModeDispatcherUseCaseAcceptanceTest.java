package net.skycomposer.sgc.gateway.bdd.writeintake.choosesynchronousorasynchronouswritesineveryclient.writemodedispatcher;

import static org.assertj.core.api.Assertions.assertThat;

import java.sql.Connection;
import java.sql.SQLException;
import java.sql.Statement;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;

import org.springframework.context.ApplicationContext;

import com.zaxxer.hikari.HikariDataSource;

import io.cucumber.java.After;
import io.cucumber.java.en.Given;
import io.cucumber.java.en.Then;
import io.cucumber.java.en.When;
import net.skycomposer.sgc.gateway.access.RecordingLog;
import net.skycomposer.sgc.gateway.access.ScenarioLoginTimer;
import net.skycomposer.sgc.gateway.access.StandInIdentityProvider;
import net.skycomposer.sgc.gateway.access.application.service.TokenLoginAdmitterUseCase;
import net.skycomposer.sgc.gateway.access.domain.PasswordLogins;
import net.skycomposer.sgc.gateway.bdd.BufferedWriteSteps;
import net.skycomposer.sgc.gateway.bdd.statementintake.RecordingProviders;
import net.skycomposer.sgc.gateway.bdd.statementintake.StandInTokenLogins;
import net.skycomposer.sgc.gateway.bdd.statementintake.passstatementsthroughunchanged.statementforwarder.StatementForwarderUseCaseAcceptanceTest;
import net.skycomposer.sgc.gateway.intake.application.port.DatabaseProviderLoader;
import net.skycomposer.sgc.gateway.intake.application.service.ProtocolSessionKeeperUseCase;
import net.skycomposer.sgc.gateway.intake.domain.ProtocolSessions;
import net.skycomposer.sgc.gateway.intake.internal.adapter.websocket.OwnWebSocketInstance;
import net.skycomposer.sgc.testsupport.TestCertificateAuthority;

/**
 * The glue of {@code write-mode-dispatcher}: Rewind Bank's teller writes synchronously and asynchronously with a Java,
 * a Python, and a Go client, each with its usual PostgreSQL driver, and with a pooled {@code sgc-jdbc} connection.
 */
public class WriteModeDispatcherUseCaseAcceptanceTest {
    private static final String TRANSACTION_ID = "[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}";

    private final WriteModeDispatcherUseCaseFixture fixture;
    private final StatementForwarderUseCaseAcceptanceTest forwarder;
    private final ApplicationContext application;
    private WriteModeDispatcherUseCaseFixture.Answer answer;
    private OwnWebSocketInstance instance;
    private HikariDataSource pool;
    private List<String> commitWarnings = List.of();
    private List<String> printed = List.of();

    WriteModeDispatcherUseCaseAcceptanceTest(final StatementForwarderUseCaseAcceptanceTest forwarder,
            final ApplicationContext application) {
        this.forwarder = forwarder;
        this.application = application;
        this.fixture = new WriteModeDispatcherUseCaseFixture(forwarder.teller());
    }

    @After(order = 2)
    public void closeThePool() {
        if (this.pool != null) {
            this.pool.close();
            this.pool = null;
        }
        if (this.instance != null) {
            this.instance.close();
            this.instance = null;
        }
    }

    // [at -> scn~write-intake.write-mode-dispatcher-answers-a-synchronous-write-with-the-databases-answer~1]
    // [at -> scn~write-intake.write-mode-dispatcher-answers-an-asynchronous-write-once-it-is-durable~1]
    @When("the teller's {} client writes {string} through the gateway")
    public void theClientWrites(final String client, final String sql) throws SQLException {
        this.answer = this.fixture.write(client, sql);
    }

    // [at -> scn~write-intake.write-mode-dispatcher-reads-an-asynchronous-write-after-its-commit~1]
    @When("the teller's {} client commits {string} and then reads the row {int} in the same session")
    public void theClientCommitsAndReads(final String client, final String sql, final int id) throws SQLException {
        this.answer = this.fixture.commitThenRead(client, sql, id);
    }

    // [at -> scn~write-intake.write-mode-dispatcher-chooses-the-write-mode-by-the-session-setting~1]
    @When("the teller's Java with the JDBC driver client sets {string} to {string} and writes {string} through the gateway")
    public void theJavaClientSetsAndWrites(final String setting, final String value, final String sql)
            throws SQLException {
        this.answer = this.fixture.javaWrite(List.of("SET " + setting + " = '" + value + "'"), sql);
    }

    @Given("the teller's pooled sgc-jdbc connection committed {string}")
    public void thePooledConnectionCommitted(final String sql) throws SQLException {
        commitOnThePool(sql);
    }

    // [at -> scn~write-intake.write-mode-dispatcher-writes-asynchronously-after-a-synchronous-commit-on-a-pooled-connection~1]
    @When("the same connection commits {string}")
    public void theSameConnectionCommits(final String sql) throws SQLException {
        this.commitWarnings = commitOnThePool(sql);
    }

    // [at -> scn~write-intake.write-mode-dispatcher-runs-the-user-guides-example-of-every-client~1]
    @When("the teller runs the user guide's example for {} with the row {int} and the key {string}")
    public void theTellerRunsTheExample(final String client, final int transfer, final String key)
            throws SQLException {
        this.printed = this.fixture.example(client, transfer, key);
    }

    // [at -> scn~write-intake.write-mode-dispatcher-runs-the-user-guides-producer-example~1]
    @When("the teller runs the user guide's producer example for {string} from the row {int}")
    public void theTellerRunsTheProducerExample(final String producer, final int firstTransfer) throws SQLException {
        this.printed = this.fixture.producerExample(producer, firstTransfer);
    }

    @Then("the example's resend is answered with the transaction ID of its first write, and its next write with another")
    public void theResendIsAnsweredWithTheFirstTransactionId() {
        assertThat(this.printed).hasSizeGreaterThanOrEqualTo(3);
        final String first = transactionId(this.printed.get(0), "first: ");
        assertThat(transactionId(this.printed.get(1), "resend: ")).isEqualTo(first);
        assertThat(transactionId(this.printed.get(2), "next: ")).isNotEqualTo(first);
    }

    private static String transactionId(final String line, final String label) {
        assertThat(line).startsWith(label + "W-SGC-96");
        final java.util.regex.Matcher id = java.util.regex.Pattern.compile(TRANSACTION_ID).matcher(line);
        assertThat(id.find()).as("a transaction ID in %s", line).isTrue();
        return id.group();
    }

    @Then("the example prints {string}")
    public void theExamplePrints(final String line) {
        assertThat(this.printed).contains(line);
    }

    @Then("the example prints an asynchronous answer of 0 rows with a notice of warning code {string}")
    public void theExamplePrintsTheAsynchronousAnswer(final String code) {
        assertThat(this.printed).anySatisfy(line -> assertThat(line).startsWith("asynchronous: 0 rows, " + code)
                .containsPattern(TRANSACTION_ID));
    }

    @Then("the client is answered with {int} row(s)")
    public void theClientIsAnsweredWithRows(final int rows) {
        assertThat(this.answer.error()).isNull();
        assertThat(this.answer.rows()).isEqualTo(rows);
    }

    @Then("the client is answered with {int} rows and a notice of warning code {string} with a transaction ID")
    public void theClientIsAnsweredWithANotice(final int rows, final String code) {
        theClientIsAnsweredWithRows(rows);
        assertThat(this.answer.notices()).anySatisfy(notice -> assertThat(notice).contains(code)
                .containsPattern(TRANSACTION_ID));
    }

    @Then("the row {int} of {string} exists at once")
    public void theRowExistsAtOnce(final int id, final String table) throws SQLException {
        assertThat(BufferedWriteSteps.rows(table, id)).isEqualTo(1);
    }

    @Then("{string} shows the state {string} once the gateway applied the log")
    public void theOutcomeShows(final String sql, final String state) throws SQLException {
        assertThat(sql).startsWith("SHOW GATEWAY OUTCOME '");
        assertThat(this.fixture.outcome(sql.substring("SHOW GATEWAY OUTCOME '".length(), sql.length() - 1)))
                .isEqualTo(state);
    }

    @Then("the read finds the row {int}")
    public void theReadFindsTheRow(final int id) {
        assertThat(this.answer.error()).isNull();
        assertThat(this.answer.read()).containsExactly(id);
    }

    @Then("the commit is answered with a warning of code {string} with a transaction ID")
    public void theCommitIsAnsweredWithAWarning(final String code) {
        assertThat(this.commitWarnings).anySatisfy(warning -> assertThat(warning).contains(code)
                .containsPattern(TRANSACTION_ID));
    }

    private List<String> commitOnThePool(final String sql) throws SQLException {
        try (Connection connection = pool().getConnection()) {
            connection.setAutoCommit(false);
            try (Statement statement = connection.createStatement()) {
                statement.executeUpdate(sql);
            }
            connection.commit();
            final List<String> warnings = WriteModeDispatcherUseCaseFixture.notices(connection.getWarnings());
            connection.setAutoCommit(true);
            return warnings;
        }
    }

    private HikariDataSource pool() {
        if (this.pool == null) {
            this.instance = new OwnWebSocketInstance(this.application, new ProtocolSessionKeeperUseCase(
                    new ProtocolSessions(10, Duration.ofSeconds(20)), Clock.systemUTC()),
                    new OwnWebSocketInstance.Options(Set.of(), 1_048_576, new StandInTokenLogins(
                            new TokenLoginAdmitterUseCase(new StandInIdentityProvider(Instant::now),
                                    new StandInIdentityProvider(Instant::now), PasswordLogins.POSTGRESQL,
                                    new ScenarioLoginTimer(Instant.now()), new RecordingLog(new ArrayList<>()))),
                            new RecordingProviders(this.application.getBean(DatabaseProviderLoader.class))));
            this.pool = SgcJdbcPoolExample.pool("localhost", this.instance.port(),
                    TestCertificateAuthority.shared().caCertificate().toString(), "teller",
                    this.forwarder.teller().password());
            this.pool.setMaximumPoolSize(1);
        }
        return this.pool;
    }
}
