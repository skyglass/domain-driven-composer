package io.github.skyglass.ddc.gateway.bdd.statementintake.routeeachstatementbyitsschemasconfiguration.statementrouteresolver;

import static org.assertj.core.api.Assertions.assertThat;

import org.springframework.jdbc.core.simple.JdbcClient;

import io.cucumber.datatable.DataTable;
import io.cucumber.java.After;
import io.cucumber.java.en.Given;
import io.cucumber.java.en.Then;
import io.cucumber.java.en.When;
import io.github.skyglass.ddc.gateway.intake.application.port.SchemaConfigurations;
import io.github.skyglass.ddc.gateway.intake.application.service.StatementRouteResolverUseCase;
import io.github.skyglass.ddc.gateway.intake.domain.Route;
import io.github.skyglass.ddc.gateway.intake.domain.RouteDecision;
import io.micrometer.core.instrument.MeterRegistry;

/**
 * The glue of {@code statement-route-resolver}: the DBA configures schemas in the configuration database, and a
 * session's statement is routed through {@link StatementRouteResolverUseCase} in the running gateway.
 */
public class StatementRouteResolverUseCaseAcceptanceTest {
    private final StatementRouteResolverUseCaseFixture fixture;
    private RouteDecision decision;

    public StatementRouteResolverUseCaseAcceptanceTest(final StatementRouteResolverUseCase resolver,
            final SchemaConfigurations configurations, final MeterRegistry registry, final JdbcClient jdbc) {
        this.fixture = new StatementRouteResolverUseCaseFixture(resolver, configurations, registry, jdbc);
    }

    @After
    public void removeConfigurations() {
        this.fixture.removeConfigurations();
    }

    @Given("schema {string} is configured as {string} on reference {string}")
    public void schemaIsConfigured(final String schema, final String mode, final String reference) {
        this.fixture.configure(schema, mode, reference);
    }

    @Given("Rewind Bank's DBA declares its schemas with SQL through the gateway on reference {string}, instead of the configurations above:")
    public void rewindBanksDbaDeclaresItsSchemas(final String reference, final DataTable schemas) {
        schemas.asMaps().forEach(row -> this.fixture.declare(reference, row.get("schema"), row.get("statement")));
    }

    @Given("a session on schema {string} routed {string} through to reference {string}")
    public void aSessionRoutedThrough(final String sessionSchema, final String sql, final String reference) {
        aSessionRoutes(sessionSchema, sql);
        theStatementPassesThroughTo(reference);
    }

    // [at -> scn~statement-intake.statement-route-resolver-passes-a-statement-through-to-its-schemas-reference~1]
    // [at -> scn~statement-intake.statement-route-resolver-passes-an-undeclared-schema-through-to-the-default-reference~1]
    // [at -> scn~statement-intake.statement-route-resolver-routes-an-unqualified-name-by-the-sessions-schema~1]
    // [at -> scn~statement-intake.statement-route-resolver-refuses-a-route-whose-path-is-not-available-yet~1]
    // [at -> scn~statement-intake.statement-route-resolver-routes-a-statement-outside-the-grammar-by-the-sessions-schema~1]
    // [at -> scn~statement-intake.statement-route-resolver-routes-the-next-statement-by-a-changed-configuration~1]
    // [at -> scn~statement-intake.statement-route-resolver-routes-rewind-banks-statements-by-its-schema-configurations~1]
    @When("a session on schema {string} routes {string}")
    public void aSessionRoutes(final String sessionSchema, final String sql) {
        this.decision = this.fixture.route(sql, sessionSchema);
    }

    @Then("the statement passes through to reference {string}")
    public void theStatementPassesThroughTo(final String reference) {
        assertThat(this.decision.refusal()).isEmpty();
        assertThat(this.decision.route()).isEqualTo(Route.PASS_THROUGH);
        assertThat(this.decision.reference()).contains(reference);
    }

    @Then("the statement is refused with error code {string} naming the route {string} and the issue {string}")
    public void theStatementIsRefused(final String code, final String route, final String issue) {
        assertThat(this.decision.route()).isEqualTo(Route.valueOf(route));
        assertThat(this.decision.refusal()).hasValueSatisfying(
                refusal -> assertThat(refusal).startsWith(code).contains(route).contains(issue));
    }

    @Then("the counter {string} with route {string} and schema {string} rose by {int}")
    public void theCounterRose(final String counter, final String route, final String schema, final int increase) {
        assertThat(counter).isEqualTo("ddc.gateway.statement.route");
        assertThat(this.fixture.countSinceLastRoute(route, schema)).isEqualTo(increase);
    }

    @Then("the audit of schema {string} shows {string}")
    public void theAuditShows(final String schema, final String changes) {
        assertThat(String.join(", ", this.fixture.auditOf(schema))).isEqualTo(changes);
    }
}
