package net.skycomposer.sgc.gateway.bdd.logapply.dropasynchronouswritespasttheirdeadline.deadlinekeeper;

import static org.awaitility.Awaitility.await;

import java.sql.SQLException;
import java.time.Duration;

import io.cucumber.java.en.Given;
import io.cucumber.java.en.Then;
import io.cucumber.java.en.When;

import net.skycomposer.sgc.gateway.bdd.writeintake.writeasynchronouslyintoabufferedschema.asynchronousoutcomereporter.AsynchronousOutcomeReporterUseCaseAcceptanceTest;
import net.skycomposer.sgc.gateway.bdd.writeintake.writeasynchronouslyintoabufferedschema.asynchronouswriteacceptor.AsynchronousWriteAcceptorUseCaseAcceptanceTest;

/**
 * The glue of {@code deadline-keeper}: Rewind Bank's teller writes asynchronously with a deadline while the gateway's
 * apply is held, and the apply keeps a write whose deadline passed as a dead letter.
 */
public class DeadlineKeeperUseCaseAcceptanceTest {
    private final AsynchronousWriteAcceptorUseCaseAcceptanceTest acceptor;
    private final AsynchronousOutcomeReporterUseCaseAcceptanceTest reporter;

    DeadlineKeeperUseCaseAcceptanceTest(final AsynchronousWriteAcceptorUseCaseAcceptanceTest acceptor,
            final AsynchronousOutcomeReporterUseCaseAcceptanceTest reporter) {
        this.acceptor = acceptor;
        this.reporter = reporter;
    }

    @Given("{int} seconds passed")
    public void secondsPassed(final int seconds) {
        final long until = System.nanoTime() + Duration.ofSeconds(seconds).toNanos();
        await().pollDelay(Duration.ofSeconds(seconds)).atMost(Duration.ofSeconds(seconds + 5L))
                .until(() -> System.nanoTime() >= until);
    }

    // [at -> scn~log-apply.deadline-keeper-keeps-a-write-past-its-deadline-as-a-dead-letter~1]
    // [at -> scn~log-apply.deadline-keeper-applies-a-write-before-its-deadline~1]
    @When("the gateway applies the log")
    public void theGatewayAppliesTheLog() throws SQLException {
        this.acceptor.releaseTheApply();
    }

    @Then("{string} shows the state {string} with the SQLSTATE {string} and the error code {string}")
    public void theOutcomeShows(final String sql, final String state, final String sqlState, final String code)
            throws SQLException {
        this.reporter.theTellerAsks(sql);
        this.reporter.theGatewayAnswersOneRow("transfers", state);
        this.reporter.theRowHasTheSqlState(sqlState, code);
    }
}
