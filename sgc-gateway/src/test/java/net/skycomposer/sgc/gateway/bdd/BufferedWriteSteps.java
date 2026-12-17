package net.skycomposer.sgc.gateway.bdd;

import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.Duration;
import java.util.Map;

import io.cucumber.java.en.Given;
import io.cucumber.java.en.Then;
import net.skycomposer.sgc.gateway.TestProtocolConnector;
import net.skycomposer.sgc.testsupport.SharedTestDatabase;

/**
 * The steps that the write intake's {@code intake-validator} and {@code asynchronous-write-acceptor} and the log
 * apply's {@code buffered-batch-applier} share: the DBA's grant to the gateway's apply login, and the rows that the
 * applier wrote, as PostgreSQL shows them.
 */
public class BufferedWriteSteps {
    private static final String REWIND_BANK = "rewind-bank";
    private static final Duration APPLIED_WITHIN = Duration.ofSeconds(10);

    /** The DBA grants the JVM's apply login the writes of the schema by the user guide's setup. */
    @Given("the gateway's apply login may write the schema {string} of reference {string}")
    public void theApplyLoginMayWrite(final String schema, final String reference) throws SQLException {
        assertThat(reference).isEqualTo(REWIND_BANK);
        SharedTestDatabase.applySetup("apply-login-grants", Map.of("SCHEMA", schema, "ROLE",
                TestProtocolConnector.APPLY_USER));
    }

    @Then("the row {int} of {string} exists once the gateway applied the log")
    public void theRowExistsOnceApplied(final int id, final String table) {
        await().atMost(APPLIED_WITHIN).until(() -> rows(table, id) == 1);
    }

    @Then("the row {int} of {string} exists once the gateway applied the log, and only once")
    public void theRowExistsOnceAppliedOnlyOnce(final int id, final String table) {
        theRowExistsOnceApplied(id, table);
        await().during(Duration.ofSeconds(1)).atMost(Duration.ofSeconds(2)).until(() -> rows(table, id) == 1);
    }

    @Then("the row {int} of {string} does not exist once the gateway applied the log")
    public void theRowDoesNotExistOnceApplied(final int id, final String table) {
        await().during(Duration.ofSeconds(1)).atMost(Duration.ofSeconds(2)).until(() -> rows(table, id) == 0);
    }

    /**
     * @param table the table, with its schema
     * @param id    the row's key
     * @return how many rows of the key PostgreSQL holds, read by the DBA
     */
    public static int rows(final String table, final int id) throws SQLException {
        try (Connection dba = SharedTestDatabase.asDba();
                PreparedStatement count = dba.prepareStatement("SELECT count(*) FROM " + table + " WHERE id = ?")) {
            count.setInt(1, id);
            try (ResultSet result = count.executeQuery()) {
                result.next();
                return result.getInt(1);
            }
        }
    }
}
