package io.github.skyglass.ddc.gateway.bdd.statementintake.declareeachschemasconfiguration.schemalister;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;

import io.cucumber.java.en.Then;
import io.cucumber.java.en.When;
import io.github.skyglass.ddc.gateway.bdd.statementintake.TellerDatabase;
import io.github.skyglass.ddc.gateway.bdd.statementintake.declareeachschemasconfiguration.DeclaredSchemasSteps;

/** The glue of {@code schema-lister}: Rewind Bank's teller lists the declarations with SQL through the gateway. */
public class SchemaListerUseCaseAcceptanceTest {
    private final DeclaredSchemasSteps steps;

    SchemaListerUseCaseAcceptanceTest(final DeclaredSchemasSteps steps) {
        this.steps = steps;
    }

    // [at -> scn~statement-intake.schema-lister-lists-the-declarations~1]
    @When("the teller lists the declarations with {string}")
    public void theTellerLists(final String sql) {
        this.steps.run(TellerDatabase.ROLE, false, sql);
    }

    @Then("the result has the columns {string}, {string}, {string}, {string}, and {string}")
    public void theResultHasTheColumns(final String first, final String second, final String third,
            final String fourth, final String fifth) {
        assertThat((Throwable) this.steps.error()).isNull();
        assertThat(this.steps.columns()).containsExactly(first, second, third, fourth, fifth);
    }

    @Then("it lists schema {string} as {string} on reference {string}, declared by {string}")
    public void itListsTheSchema(final String schema, final String mode, final String reference,
            final String declaredBy) {
        assertThat(this.steps.rows()).anySatisfy(row -> {
            assertThat(row.subList(0, 4)).isEqualTo(List.of(schema, mode, reference, declaredBy));
            assertThat(row.get(4)).isNotBlank();
        });
    }
}
