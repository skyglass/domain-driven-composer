package net.skycomposer.sgc.gateway.bdd.statementintake.routeeachstatementbyitsschemasconfiguration.statementrouteresolver;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.jdbc.core.simple.JdbcClient;

import io.cucumber.java.After;
import io.cucumber.java.en.Given;
import io.cucumber.java.en.Then;
import io.cucumber.java.en.When;
import net.skycomposer.sgc.gateway.intake.application.port.SchemaConfigurations;
import net.skycomposer.sgc.gateway.intake.application.service.StatementRouteResolverUseCase;
import net.skycomposer.sgc.gateway.intake.domain.Route;
import net.skycomposer.sgc.gateway.intake.domain.RouteDecision;
import io.micrometer.core.instrument.MeterRegistry;

/**
 * The glue of {@code statement-route-resolver}: the DBA configures schemas in the configuration database, and a
 * session's statement is routed through {@link StatementRouteResolverUseCase} in the running gateway.
 */
public class StatementRouteResolverUseCaseAcceptanceTest {
    private final StatementRouteResolverUseCaseFixture fixture;
    private final String defaultReference;
    private RouteDecision decision;

    public StatementRouteResolverUseCaseAcceptanceTest(final StatementRouteResolverUseCase resolver,
            final SchemaConfigurations configurations, final MeterRegistry registry, final JdbcClient jdbc,
            @Value("${sgc.gateway.default-reference}") final String defaultReference) {
        this.fixture = new StatementRouteResolverUseCaseFixture(resolver, configurations, registry, jdbc);
        this.defaultReference = defaultReference;
    }

    @After
    public void removeConfigurations() {
        this.fixture.removeConfigurations();
    }

    @Given("schema {string} is configured as {string} on reference {string}")
    public void schemaIsConfigured(final String schema, final String mode, final String reference) {
        this.fixture.configure(schema, mode, reference);
    }

    @Given("schema {string} has no configuration")
    public void schemaHasNoConfiguration(final String schema) {
        this.fixture.removeConfiguration(schema);
    }

    @Given("Rewind Bank's DBA created its schemas {string}, {string}, and {string} on the default reference {string}, and declared none of them, instead of the configurations above")
    public void rewindBanksDbaCreatedItsSchemas(final String first, final String second, final String third,
            final String reference) {
        assertThat(reference).isEqualTo(this.defaultReference);
        this.fixture.createWithoutDeclaration(List.of(first, second, third));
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
        assertThat(counter).isEqualTo("sgc.gateway.statement.route");
        assertThat(this.fixture.countSinceLastRoute(route, schema)).isEqualTo(increase);
    }

    @Then("the audit of schema {string} shows {string}")
    public void theAuditShows(final String schema, final String changes) {
        assertThat(String.join(", ", this.fixture.auditOf(schema))).isEqualTo(changes);
    }
}
