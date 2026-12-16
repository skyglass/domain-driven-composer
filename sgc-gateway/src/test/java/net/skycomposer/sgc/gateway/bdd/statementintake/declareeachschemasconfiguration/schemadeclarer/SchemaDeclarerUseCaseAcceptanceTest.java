package net.skycomposer.sgc.gateway.bdd.statementintake.declareeachschemasconfiguration.schemadeclarer;

import static org.assertj.core.api.Assertions.assertThat;

import io.cucumber.java.en.Then;
import io.cucumber.java.en.When;
import net.skycomposer.sgc.gateway.bdd.statementintake.TellerDatabase;
import net.skycomposer.sgc.gateway.bdd.statementintake.declareeachschemasconfiguration.DeclaredSchemasSteps;

/**
 * The glue of {@code schema-declarer}: Rewind Bank's teller sends a removed declaration statement with SQL through the
 * gateway's protocol connector, with the PostgreSQL JDBC driver, and writes to its schema without a declaration.
 */
public class SchemaDeclarerUseCaseAcceptanceTest {
    private final DeclaredSchemasSteps steps;

    SchemaDeclarerUseCaseAcceptanceTest(final DeclaredSchemasSteps steps) {
        this.steps = steps;
    }

    // [at -> scn~statement-intake.schema-declarer-refuses-a-removed-declaration-statement~1]
    // [at -> scn~statement-intake.schema-declarer-passes-a-schema-the-dba-created-through-without-a-declaration~1]
    @When("the teller runs {string}")
    public void theTellerRuns(final String sql) {
        this.steps.run(TellerDatabase.ROLE, false, sql);
    }

    // [at -> scn~statement-intake.schema-declarer-refuses-a-removed-declaration-statement-inside-a-transaction~1]
    @When("the teller runs {string} inside a transaction")
    public void theTellerRunsInsideATransaction(final String sql) {
        this.steps.run(TellerDatabase.ROLE, true, sql);
    }

    @Then("the statement is refused with SQLSTATE {string} and error code {string}, whose mitigation says that a schema needs no declaration")
    public void theStatementIsRefusedAsRemoved(final String sqlState, final String code) {
        assertThat((Throwable) this.steps.error()).isNotNull();
        assertThat(this.steps.error().getSQLState()).isEqualTo(sqlState);
        assertThat(this.steps.error().getMessage()).contains(code + ":").contains("a schema needs no declaration")
                .contains("Ask the DBA to create the schema");
    }

    @Then("the teller's {string} still completes through the gateway on reference {string}")
    public void theTellersStatementStillCompletes(final String sql, final String reference) {
        assertThat(reference).isEqualTo(DeclaredSchemasSteps.REWIND_BANK);
        this.steps.run(TellerDatabase.ROLE, false, sql);
        assertThat((Throwable) this.steps.error()).isNull();
    }
}
