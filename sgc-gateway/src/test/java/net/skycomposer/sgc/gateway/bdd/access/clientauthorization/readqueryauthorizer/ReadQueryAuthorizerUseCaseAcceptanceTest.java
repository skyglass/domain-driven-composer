package net.skycomposer.sgc.gateway.bdd.access.clientauthorization.readqueryauthorizer;

import static org.assertj.core.api.Assertions.assertThat;

import java.sql.Connection;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;

import io.cucumber.java.en.Then;
import io.cucumber.java.en.When;
import net.skycomposer.sgc.gateway.bdd.statementintake.passstatementsthroughunchanged.statementforwarder.StatementForwarderUseCaseAcceptanceTest;

/**
 * The glue of {@code read-query-authorizer}: Rewind Bank's teller reads through the gateway's protocol connector, in
 * its own PostgreSQL session, as its own role.
 */
public class ReadQueryAuthorizerUseCaseAcceptanceTest {
    private final StatementForwarderUseCaseAcceptanceTest forwarder;
    private String answer;

    ReadQueryAuthorizerUseCaseAcceptanceTest(final StatementForwarderUseCaseAcceptanceTest forwarder) {
        this.forwarder = forwarder;
    }

    // [at -> scn~access.read-query-authorizer-runs-the-read-as-the-client~1]
    @When("the teller reads {string} through the gateway")
    public void theTellerReads(final String sql) throws SQLException {
        try (Connection session = this.forwarder.teller().throughTheGateway("rewind-bank", "");
                Statement statement = session.createStatement(); ResultSet rows = statement.executeQuery(sql)) {
            assertThat(rows.next()).isTrue();
            this.answer = rows.getString(1);
        }
    }

    @Then("the read answers the role {string}")
    public void theReadAnswersTheRole(final String role) {
        assertThat(this.answer).isEqualTo(role);
    }
}
