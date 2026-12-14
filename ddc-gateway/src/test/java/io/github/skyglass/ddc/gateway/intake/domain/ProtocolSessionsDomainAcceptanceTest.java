package io.github.skyglass.ddc.gateway.intake.domain;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Duration;
import java.time.Instant;
import java.util.Optional;

import io.cucumber.java.en.Given;
import io.cucumber.java.en.Then;
import io.cucumber.java.en.When;

/**
 * The rules of {@link ProtocolSessions} ({@code dom~protocol-sessions~1}), on domain objects and without Spring: the
 * glue counts the open sessions and keeps the time, as the keeper does.
 */
public class ProtocolSessionsDomainAcceptanceTest {
    private static final Instant DRAIN_START = Instant.parse("2026-12-10T10:00:00Z");

    private int sessionLimit;
    private Duration drainTimeout;
    private ProtocolSessions sessions;
    private int open;
    private boolean draining;
    private boolean inTransaction;
    private Instant idleSince = DRAIN_START.minusSeconds(60);
    private Optional<Refusal> refusal;

    @Given("the session limit is {int}")
    public void theSessionLimitIs(final int limit) {
        this.sessionLimit = limit;
    }

    @Given("the drain timeout is {int} seconds")
    public void theDrainTimeoutIs(final int seconds) {
        this.drainTimeout = Duration.ofSeconds(seconds);
        this.sessions = new ProtocolSessions(this.sessionLimit, this.drainTimeout);
    }

    @Given("{int} session(s) is/are open")
    public void sessionsAreOpen(final int sessions) {
        this.open = sessions;
    }

    @Given("no session is open")
    public void noSessionIsOpen() {
        this.open = 0;
    }

    @Given("1 idle session is open")
    public void anIdleSessionIsOpen() {
        this.open = 1;
        this.inTransaction = false;
    }

    @Given("1 session in a transaction is open")
    public void aSessionInATransactionIsOpen() {
        this.open = 1;
        this.inTransaction = true;
    }

    // [at -> scn~domain-protocol-sessions_ends-idle-sessions-at-once~1]
    // [at -> scn~domain-protocol-sessions_ends-a-transaction-session-at-the-drain-timeout~1]
    @When("the instance drains")
    public void theInstanceDrains() {
        this.draining = true;
    }

    // [at -> scn~domain-protocol-sessions_admits-a-session-below-the-limit~1]
    // [at -> scn~domain-protocol-sessions_refuses-a-session-at-the-limit~1]
    // [at -> scn~domain-protocol-sessions_refuses-every-session-while-draining~1]
    @When("a session is admitted")
    public void aSessionIsAdmitted() {
        admit();
    }

    // [at -> scn~domain-protocol-sessions_admits-again-when-a-session-ends~1]
    @When("one session ends and a session is admitted")
    public void oneSessionEndsAndASessionIsAdmitted() {
        this.open--;
        admit();
    }

    // [at -> scn~domain-protocol-sessions_ends-a-transaction-session-when-its-transaction-ends~1]
    @When("its transaction ends {int} seconds later")
    public void itsTransactionEnds(final int seconds) {
        this.inTransaction = false;
        this.idleSince = DRAIN_START.plusSeconds(seconds);
    }

    @Then("it is admitted, and {int} sessions are open")
    public void itIsAdmitted(final int sessions) {
        assertThat(this.refusal).isEmpty();
        assertThat(this.open).isEqualTo(sessions);
    }

    @Then("it is refused with SQLSTATE {string}, and {int} sessions are open")
    public void itIsRefusedAndOpen(final String sqlState, final int sessions) {
        itIsRefused(sqlState);
        assertThat(this.open).isEqualTo(sessions);
    }

    @Then("it is refused with SQLSTATE {string}")
    public void itIsRefused(final String sqlState) {
        assertThat(this.refusal).map(Refusal::sqlState).contains(sqlState);
        assertThat(this.refusal.orElseThrow().message()).matches("E-DDC-4[12]: .*");
    }

    @Then("the session ends at once")
    public void theSessionEndsAtOnce() {
        assertThat(this.draining).isTrue();
        final Instant expected = this.idleSince.isAfter(DRAIN_START) ? this.idleSince : DRAIN_START;
        assertThat(endOfTheSession()).isEqualTo(expected);
    }

    @Then("the session ends {int} seconds later, even in its transaction")
    public void theSessionEndsLater(final int seconds) {
        assertThat(this.inTransaction).isTrue();
        assertThat(endOfTheSession()).isEqualTo(DRAIN_START.plusSeconds(seconds));
    }

    private Instant endOfTheSession() {
        return this.inTransaction ? this.sessions.drainDeadline(DRAIN_START)
                : this.sessions.endOfIdle(DRAIN_START, this.idleSince);
    }

    private void admit() {
        this.refusal = this.sessions.refusal(this.open, this.draining);
        if (this.refusal.isEmpty()) {
            this.open++;
        }
    }
}
