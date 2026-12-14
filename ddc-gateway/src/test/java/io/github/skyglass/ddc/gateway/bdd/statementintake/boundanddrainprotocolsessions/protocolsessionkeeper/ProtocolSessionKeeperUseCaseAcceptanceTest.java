package io.github.skyglass.ddc.gateway.bdd.statementintake.boundanddrainprotocolsessions.protocolsessionkeeper;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.catchThrowableOfType;
import static org.awaitility.Awaitility.await;

import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.time.Clock;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CompletableFuture;

import org.springframework.boot.availability.ApplicationAvailability;
import org.springframework.boot.availability.ReadinessState;
import org.springframework.context.ApplicationContext;
import org.testcontainers.postgresql.PostgreSQLContainer;

import io.cucumber.java.After;
import io.cucumber.java.en.Given;
import io.cucumber.java.en.Then;
import io.cucumber.java.en.When;
import io.github.skyglass.ddc.gateway.bdd.statementintake.TellerDatabase;
import io.github.skyglass.ddc.gateway.bdd.statementintake.TellerSteps;
import io.github.skyglass.ddc.gateway.intake.application.service.ProtocolSessionKeeperUseCase;
import io.github.skyglass.ddc.gateway.intake.domain.ProtocolSessions;
import io.github.skyglass.ddc.gateway.intake.internal.adapter.protocol.OwnProtocolInstance;
import io.github.skyglass.ddc.testsupport.SharedTestDatabase;

/**
 * The glue of {@code protocol-session-keeper}: Rewind Bank's tellers log in through a protocol instance of the
 * scenario's own, with its session limit and drain timeout, which the scenario fills and drains as a shutdown would.
 */
public class ProtocolSessionKeeperUseCaseAcceptanceTest {
    private static final String REWIND_BANK = "rewind-bank";
    private static final int ROOMY_LIMIT = 10;
    private static final Duration DEFAULT_DRAIN_TIMEOUT = Duration.ofSeconds(20);
    /** How long a session may take to end once the instance ends it. */
    private static final Duration AT_ONCE = Duration.ofSeconds(2);

    private final ApplicationContext application;
    private final ApplicationAvailability availability;
    private final TellerDatabase teller;
    private final List<Connection> sessions = new ArrayList<>();
    private int sessionLimit = ROOMY_LIMIT;
    private Duration drainTimeout = DEFAULT_DRAIN_TIMEOUT;
    private OwnProtocolInstance instance;
    private CompletableFuture<Void> drained;
    private SQLException refusal;
    private SQLException commitFailure;
    private String transaction;

    ProtocolSessionKeeperUseCaseAcceptanceTest(final ApplicationContext application,
            final ApplicationAvailability availability, final TellerSteps teller) {
        this.application = application;
        this.availability = availability;
        this.teller = teller.teller();
    }

    @After(order = 1)
    public void closeTheInstance() throws Exception {
        for (final Connection session : this.sessions) {
            session.close();
        }
        if (this.instance != null) {
            this.instance.close();
        }
    }

    @Given("the instance takes at most {int} protocol sessions")
    public void theInstanceTakesAtMost(final int limit) {
        this.sessionLimit = limit;
    }

    @Given("the instance's drain timeout is {int} seconds")
    public void theDrainTimeoutIs(final int seconds) {
        this.drainTimeout = Duration.ofSeconds(seconds);
    }

    @Given("two tellers are logged in through the gateway")
    public void twoTellersAreLoggedIn() throws SQLException {
        logIn();
        logIn();
    }

    @Given("a teller is logged in through the gateway and runs no statement")
    public void aTellerIsLoggedIn() throws SQLException {
        logIn();
    }

    @Given("a teller is logged in through the gateway and has begun a transaction")
    public void aTellerHasBegunATransaction() throws SQLException {
        final Connection session = logIn();
        session.setAutoCommit(false);
        try (Statement statement = session.createStatement();
                ResultSet id = statement.executeQuery("SELECT pg_current_xact_id()::text")) {
            id.next();
            this.transaction = id.getString(1);
        }
    }

    // [at -> scn~statement-intake.protocol-session-keeper-refuses-a-session-above-the-limit~1]
    @When("a third teller logs in through the gateway")
    public void aThirdTellerLogsIn() {
        this.refusal = catchThrowableOfType(SQLException.class, this::logIn);
    }

    // [at -> scn~statement-intake.protocol-session-keeper-ends-idle-sessions-when-the-instance-drains~1]
    // [at -> scn~statement-intake.protocol-session-keeper-lets-a-transaction-finish-within-the-drain-timeout~1]
    // [at -> scn~statement-intake.protocol-session-keeper-ends-a-transaction-that-outlasts-the-drain-timeout~1]
    @When("the instance starts to drain")
    public void theInstanceStartsToDrain() {
        this.drained = instance().drain();
    }

    @When("the teller commits the transaction {int} second later")
    public void theTellerCommitsLater(final int seconds) {
        waitFor(Duration.ofSeconds(seconds));
        this.commitFailure = catchThrowableOfType(SQLException.class, () -> this.sessions.getFirst().commit());
    }

    @When("{int} seconds pass without a commit")
    public void secondsPassWithoutACommit(final int seconds) {
        assertThat(this.drained).isNotDone();
        await().atMost(Duration.ofSeconds(seconds).plus(AT_ONCE)).until(this.drained::isDone);
    }

    @Then("the login is refused with SQLSTATE {string} and an error code whose mitigation names more instances and the session limit")
    public void theLoginIsRefusedAboveTheLimit(final String sqlState) {
        assertThat((Throwable) this.refusal).isNotNull();
        assertThat(this.refusal.getSQLState()).isEqualTo(sqlState);
        assertThat(this.refusal.getMessage()).contains("E-DDC-41:").contains("run more gateway instances")
                .contains("ddc.gateway.protocol.max-sessions");
    }

    @Then("the instance still reports itself ready")
    public void theInstanceStillReportsItselfReady() throws SQLException {
        assertThat(this.availability.getReadinessState()).isEqualTo(ReadinessState.ACCEPTING_TRAFFIC);
        for (final Connection session : this.sessions) {
            assertThat(currentUser(session)).isEqualTo(TellerDatabase.ROLE);
        }
    }

    @Then("the teller's session ends with SQLSTATE {string} and an error code whose mitigation says to reconnect")
    public void theSessionEndsWithAMitigation(final String sqlState) {
        final SQLException ended = endOfTheSession(AT_ONCE);
        assertThat(ended.getSQLState()).isEqualTo(sqlState);
        assertThat(ended.getMessage()).contains("E-DDC-42:").contains("Reconnect");
    }

    @Then("the instance accepts no new session")
    public void theInstanceAcceptsNoNewSession() {
        final SQLException refused = catchThrowableOfType(SQLException.class,
                () -> this.teller.throughPort(this.instance.port(), REWIND_BANK).close());
        assertThat((Throwable) refused).isNotNull();
        assertThat(refused.getSQLState()).isEqualTo("08001");
    }

    @Then("the commit succeeds")
    public void theCommitSucceeds() throws SQLException {
        assertThat((Throwable) this.commitFailure).isNull();
        assertThat(transactionStatus()).isEqualTo("committed");
    }

    @Then("the teller's session then ends with SQLSTATE {string}")
    public void theSessionThenEnds(final String sqlState) {
        assertThat(endOfTheSession(AT_ONCE).getSQLState()).isEqualTo(sqlState);
    }

    @Then("the teller's session ends with SQLSTATE {string}")
    public void theSessionEnds(final String sqlState) {
        assertThat(endOfTheSession(AT_ONCE).getSQLState()).isEqualTo(sqlState);
    }

    @Then("the transaction is rolled back")
    public void theTransactionIsRolledBack() {
        await().atMost(AT_ONCE).untilAsserted(() -> assertThat(transactionStatus()).isEqualTo("aborted"));
    }

    private SQLException endOfTheSession(final Duration within) {
        await().atMost(within).until(this.drained::isDone);
        final SQLException ended = catchThrowableOfType(SQLException.class,
                () -> currentUser(this.sessions.getFirst()));
        assertThat((Throwable) ended).isNotNull();
        return ended;
    }

    private Connection logIn() throws SQLException {
        final Connection session = this.teller.throughPort(instance().port(), REWIND_BANK);
        this.sessions.add(session);
        return session;
    }

    private OwnProtocolInstance instance() {
        if (this.instance == null) {
            this.instance = new OwnProtocolInstance(this.application, new ProtocolSessionKeeperUseCase(
                    new ProtocolSessions(this.sessionLimit, this.drainTimeout), Clock.systemUTC()));
        }
        return this.instance;
    }

    private String transactionStatus() throws SQLException {
        final PostgreSQLContainer container = SharedTestDatabase.container();
        try (Connection dba = DriverManager.getConnection(SharedTestDatabase.verifiedJdbcUrl(),
                container.getUsername(), container.getPassword());
                PreparedStatement status = dba.prepareStatement("SELECT pg_xact_status(?::xid8)")) {
            status.setString(1, this.transaction);
            try (ResultSet result = status.executeQuery()) {
                result.next();
                return result.getString(1);
            }
        }
    }

    private static String currentUser(final Connection session) throws SQLException {
        try (Statement statement = session.createStatement();
                ResultSet user = statement.executeQuery("SELECT current_user")) {
            user.next();
            return user.getString(1);
        }
    }

    /** Lets the scenario's time pass, as a teller thinks before committing. */
    private static void waitFor(final Duration time) {
        await().pollDelay(time).atMost(time.plusSeconds(1)).until(() -> true);
    }
}
