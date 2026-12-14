package io.github.skyglass.ddc.gateway.bdd.statementintake.declareeachschemasconfiguration.schemadeclarer;

import static org.assertj.core.api.Assertions.assertThat;

import org.springframework.beans.factory.annotation.Value;

import io.cucumber.java.en.Given;
import io.cucumber.java.en.Then;
import io.cucumber.java.en.When;
import io.github.skyglass.ddc.gateway.bdd.statementintake.TellerDatabase;
import io.github.skyglass.ddc.gateway.bdd.statementintake.declareeachschemasconfiguration.DeclaredSchemasSteps;
import io.github.skyglass.ddc.gateway.intake.application.service.StatementRouteResolverUseCase;
import io.github.skyglass.ddc.gateway.intake.domain.Route;
import io.github.skyglass.ddc.gateway.intake.domain.RouteDecision;

/**
 * The glue of {@code schema-declarer}: Rewind Bank's teller, and a role that may not, declare a schema and end its
 * declaration with SQL through the gateway's protocol connector, with the PostgreSQL JDBC driver.
 */
public class SchemaDeclarerUseCaseAcceptanceTest {
    private static final String AUDITOR = "auditor";

    private final DeclaredSchemasSteps steps;
    private final StatementRouteResolverUseCase resolver;
    private final String defaultReference;

    SchemaDeclarerUseCaseAcceptanceTest(final DeclaredSchemasSteps steps, final StatementRouteResolverUseCase resolver,
            @Value("${ddc.gateway.default-reference}") final String defaultReference) {
        this.steps = steps;
        this.resolver = resolver;
        this.defaultReference = defaultReference;
    }

    @Given("the DBA created role {string} with a password and USAGE on schema {string}")
    public void theDbaCreatedARoleWithUsage(final String role, final String schema) {
        assertThat(role + " " + schema).isEqualTo(AUDITOR + " accounts");
        this.steps.teller().createUser(role);
    }

    @Given("the DBA granted CREATE on database {string} to {string}")
    public void theDbaGrantedCreate(final String database, final String role) {
        assertThat(database + " " + role).isEqualTo(DeclaredSchemasSteps.REWIND_BANK + " " + TellerDatabase.ROLE);
        this.steps.teller().grantCreate();
    }

    // [at -> scn~statement-intake.schema-declarer-declares-an-owned-schema~1]
    // [at -> scn~statement-intake.schema-declarer-creates-a-schema-that-does-not-exist-yet~1]
    // [at -> scn~statement-intake.schema-declarer-refuses-another-reference-than-the-sessions~1]
    // [at -> scn~statement-intake.schema-declarer-refuses-a-second-declaration~1]
    // [at -> scn~statement-intake.schema-declarer-ends-a-declaration~1]
    // [at -> scn~statement-intake.schema-declarer-refuses-to-end-an-undeclared-schema~1]
    @When("the teller runs {string}")
    public void theTellerRuns(final String sql) {
        this.steps.run(TellerDatabase.ROLE, false, sql);
    }

    // [at -> scn~statement-intake.schema-declarer-refuses-a-declaration-inside-a-transaction~1]
    @When("the teller runs {string} inside a transaction")
    public void theTellerRunsInsideATransaction(final String sql) {
        this.steps.run(TellerDatabase.ROLE, true, sql);
    }

    // [at -> scn~statement-intake.schema-declarer-refuses-a-role-that-neither-owns-nor-administers-the-schema~1]
    @When("the auditor runs {string} through the gateway")
    public void theAuditorRuns(final String sql) {
        this.steps.run(AUDITOR, false, sql);
    }

    @Then("the next transaction on another instance takes the route {string} for schema {string}")
    public void theNextTransactionTakesTheRoute(final String route, final String schema) {
        final RouteDecision decision = this.resolver.resolve("SELECT 1 FROM " + schema + ".account", "public");
        assertThat(decision.route()).isEqualTo(Route.valueOf(route));
        assertThat(decision.reference()).contains(DeclaredSchemasSteps.REWIND_BANK);
    }

    @Then("the next transaction takes the route {string} to the default reference for schema {string}")
    public void theNextTransactionTakesTheDefaultRoute(final String route, final String schema) {
        final RouteDecision decision = this.resolver.resolve("SELECT 1 FROM " + schema + ".account", "public");
        assertThat(decision.route()).isEqualTo(Route.valueOf(route));
        assertThat(decision.reference()).contains(this.defaultReference);
    }

    @Then("schema {string} exists on the reference, owned by {string}")
    public void schemaExistsOwnedBy(final String schema, final String owner) {
        assertThat(this.steps.teller().owner(schema)).contains(owner);
    }

    @Then("the statement is refused with SQLSTATE {string} and an error code whose mitigation says to run it outside a transaction")
    public void theStatementIsRefusedInsideATransaction(final String sqlState) {
        assertThat((Throwable) this.steps.error()).isNotNull();
        assertThat(this.steps.error().getSQLState()).isEqualTo(sqlState);
        assertThat(this.steps.error().getMessage()).containsPattern("E-DDC-\\d+").contains("outside a transaction");
    }

    @Then("the statement is refused with an error code {string} naming reference {string} and the session's reference {string}")
    public void theStatementIsRefusedOnAnotherReference(final String code, final String reference,
            final String sessionReference) {
        assertThat((Throwable) this.steps.error()).isNotNull();
        assertThat(this.steps.error().getMessage()).contains(code + ":").contains("'" + reference + "'")
                .contains("connected to '" + sessionReference + "'");
    }

    @Then("schema {string} has no declaration, and its audit row records the drop by {string}")
    public void schemaHasNoDeclarationAndItsDropIsAudited(final String schema, final String role) {
        assertThat(this.steps.jdbc().sql("SELECT count(*) FROM ddc.ddc_gateway_schema WHERE schema_name = :schema")
                .param("schema", schema).query(Integer.class).single()).isZero();
        assertThat(this.steps.jdbc().sql("SELECT changed_by || ' ' || mode_before || ' ' || coalesce(mode_after, '-') "
                + "|| ' ' || coalesce(reference_after, '-') FROM ddc.ddc_gateway_schema_audit WHERE schema_name = "
                + ":schema ORDER BY id").param("schema", schema).query(String.class).list())
                .last().isEqualTo(role + " PASS_THROUGH - -");
    }
}
