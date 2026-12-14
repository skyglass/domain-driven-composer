package io.github.skyglass.ddc.gateway.bdd;

import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.Duration;

import io.cucumber.java.PendingException;
import io.cucumber.java.en.Given;
import io.cucumber.java.en.Then;
import io.github.skyglass.ddc.testsupport.SharedTestDatabase;

/**
 * The steps that the write intake's {@code intake-validator} and {@code asynchronous-write-acceptor} and the log
 * apply's {@code buffered-batch-applier} share: the DBA's grant to the gateway's apply login, and the rows that the
 * applier wrote, as PostgreSQL shows them.
 */
public class BufferedWriteSteps {
    private static final String REWIND_BANK = "rewind-bank";
    private static final Duration APPLIED_WITHIN = Duration.ofSeconds(10);

    @Given("the gateway's apply login may write the schema {string} of reference {string}")
    public void theApplyLoginMayWrite(final String schema, final String reference) {
        assertThat(reference).isEqualTo(REWIND_BANK);
        throw new PendingException("missing boundary: the apply login's block of the user guide's database setup, "
                + "applied with SharedTestDatabase.applySetup for schema " + schema);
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
