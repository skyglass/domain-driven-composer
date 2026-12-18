package net.skycomposer.sgc.gateway.bdd.writeintake.orderasynchronouswritesofaproducer.producersessionkeeper;

import static org.assertj.core.api.Assertions.assertThat;

import java.sql.SQLException;

import io.cucumber.java.en.Given;
import io.cucumber.java.en.Then;
import io.cucumber.java.en.When;

import net.skycomposer.sgc.gateway.bdd.writeintake.writeasynchronouslyintoabufferedschema.asynchronouswriteacceptor.AsynchronousWriteAcceptorUseCaseAcceptanceTest;

/**
 * The glue of {@code producer-session-keeper}: Rewind Bank's teller sends a producer's asynchronous writes into the
 * schema {@code transfers} through the gateway's protocol connector, each naming the producer, its epoch, and its
 * sequence number, and reads the answers as the acceptor's glue records them.
 */
public class ProducerSessionKeeperUseCaseAcceptanceTest {
    private final AsynchronousWriteAcceptorUseCaseAcceptanceTest acceptor;

    ProducerSessionKeeperUseCaseAcceptanceTest(final AsynchronousWriteAcceptorUseCaseAcceptanceTest acceptor) {
        this.acceptor = acceptor;
    }

    @Given("the producer {string} of the teller has {int} transactions in {string} that wait for the apply, the in-flight limit")
    public void theProducerHasTransactionsInFlight(final String producer, final int count, final String schema)
            throws SQLException {
        for (int sequence = 1; sequence <= count; ++sequence) {
            this.acceptor.theTellerWrites("/* sgc: async key='" + producer + "-" + sequence + "' producer='" + producer
                    + "' epoch='1' seq='" + sequence + "' */ INSERT INTO " + schema + ".transfer (id, amount) VALUES ("
                    + (4814 + sequence) + ", 10)");
        }
    }

    // [at -> scn~write-intake.producer-session-keeper-takes-a-producers-writes-in-sequence~1]
    // [at -> scn~write-intake.producer-session-keeper-refuses-a-repeat-under-another-key~1]
    // [at -> scn~write-intake.producer-session-keeper-refuses-a-gap~1]
    // [at -> scn~write-intake.producer-session-keeper-fences-an-older-epoch~1]
    @When("the teller's producer sends {string} and then {string}")
    public void theProducerSends(final String first, final String second) throws SQLException {
        this.acceptor.theTellerWritesThen(first, second);
    }

    // [at -> scn~write-intake.producer-session-keeper-answers-a-resend-in-sequence~1]
    @When("the teller's producer sends {string} twice")
    public void theProducerSendsTwice(final String sql) throws SQLException {
        this.acceptor.theTellerWritesTwice(sql);
    }

    // [at -> scn~write-intake.producer-session-keeper-refuses-a-write-beyond-the-in-flight-limit~1]
    @When("the teller's producer sends {string}")
    public void theProducerSendsOne(final String sql) throws SQLException {
        this.acceptor.theTellerWrites(sql);
    }

    @Then("the refusal names the expected sequence number {long}")
    public void theRefusalNamesTheExpectedNumber(final long expected) {
        assertThat(this.acceptor.lastRefusal()).contains("the expected sequence number is " + expected);
    }
}
