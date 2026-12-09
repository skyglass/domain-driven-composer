package io.github.skyglass.ddc.gateway.intake.domain;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.Optional;

import io.cucumber.java.en.Given;
import io.cucumber.java.en.Then;
import io.cucumber.java.en.When;

/**
 * The rules of {@link SchemaDeclarationDomainService} ({@code dom~schema-declaration-domain-service~1}), on domain
 * objects and without Spring.
 */
public class SchemaDeclarationDomainServiceDomainAcceptanceTest {
    private String role = "";
    private ClientSession session;
    private SchemaDeclarationDomainService rules;
    private boolean inTransaction;
    private Optional<Boolean> administers = Optional.empty();
    private boolean declared;
    private SchemaDeclarationDecision decision;

    @Given("a client session of role {string} on reference {string} of the gateway's database {string}")
    public void aClientSession(final String sessionRole, final String reference, final String database) {
        this.role = sessionRole;
        this.session = new ClientSession(reference, "public");
        this.rules = new SchemaDeclarationDomainService(database);
    }

    @Given("^schema \"([^\"]*)\" exists, (administered|not administered) by the role, and is (declared|not declared)$")
    public void schemaExists(final String schema, final String administered, final String declaration) {
        this.administers = Optional.of("administered".equals(administered));
        this.declared = "declared".equals(declaration);
    }

    @Given("schema {string} does not exist")
    public void schemaDoesNotExist(final String schema) {
        this.administers = Optional.empty();
        this.declared = false;
    }

    @Given("the session is inside a transaction")
    public void theSessionIsInsideATransaction() {
        this.inTransaction = true;
    }

    // [at -> scn~domain-schema-declaration-domain-service_declares-an-administered-schema-pass-through~1]
    // [at -> scn~domain-schema-declaration-domain-service_creates-a-schema-that-does-not-exist-yet~1]
    // [at -> scn~domain-schema-declaration-domain-service_refuses-a-declaration-inside-a-transaction~1]
    // [at -> scn~domain-schema-declaration-domain-service_refuses-a-second-declaration~1]
    // [at -> scn~domain-schema-declaration-domain-service_refuses-a-role-that-does-not-administer-the-schema~1]
    @When("the session declares schema {string}")
    public void theSessionDeclares(final String schema) {
        decide(new GatewayStatement.Declare(schema, Optional.empty(), Optional.empty()));
    }

    // [at -> scn~domain-schema-declaration-domain-service_refuses-another-reference-than-the-sessions~1]
    @When("the session declares schema {string} at reference {string}")
    public void theSessionDeclaresAt(final String schema, final String reference) {
        decide(new GatewayStatement.Declare(schema, Optional.empty(), Optional.of(reference)));
    }

    // [at -> scn~domain-schema-declaration-domain-service_refuses-another-database-than-the-gateways~1]
    @When("the session declares schema {string} using database {string}")
    public void theSessionDeclaresUsing(final String schema, final String database) {
        decide(new GatewayStatement.Declare(schema, Optional.of(database), Optional.empty()));
    }

    // [at -> scn~domain-schema-declaration-domain-service_ends-a-declaration~1]
    // [at -> scn~domain-schema-declaration-domain-service_refuses-to-end-an-undeclared-schema~1]
    // [at -> scn~domain-schema-declaration-domain-service_refuses-to-end-inside-a-transaction~1]
    // [at -> scn~domain-schema-declaration-domain-service_refuses-to-end-for-a-role-that-does-not-administer-the-schema~1]
    @When("the session ends the declaration of schema {string}")
    public void theSessionEnds(final String schema) {
        decide(new GatewayStatement.EndDeclaration(schema));
    }

    private void decide(final GatewayStatement statement) {
        this.decision = this.rules.decide(statement, this.session,
                new SessionFacts(this.role, this.inTransaction, this.administers), this.declared);
    }

    @Then("schema {string} is declared {string} on reference {string} by {string}")
    public void schemaIsDeclared(final String schema, final String mode, final String reference,
            final String declaredBy) {
        assertThat(this.decision).isEqualTo(new SchemaDeclarationDecision.Declare(
                new SchemaConfiguration(schema, SchemaMode.valueOf(mode), reference), false, declaredBy));
    }

    @Then("schema {string} is created in the session, then declared {string} on reference {string} by {string}")
    public void schemaIsCreatedThenDeclared(final String schema, final String mode, final String reference,
            final String declaredBy) {
        assertThat(this.decision).isEqualTo(new SchemaDeclarationDecision.Declare(
                new SchemaConfiguration(schema, SchemaMode.valueOf(mode), reference), true, declaredBy));
    }

    @Then("the declaration of schema {string} ends, by {string}")
    public void theDeclarationEnds(final String schema, final String endedBy) {
        assertThat(this.decision).isEqualTo(new SchemaDeclarationDecision.End(schema, endedBy));
    }

    @Then("it is refused with SQLSTATE {string} and error code {string}")
    public void itIsRefused(final String sqlState, final String code) {
        assertThat(this.decision).isInstanceOfSatisfying(SchemaDeclarationDecision.Refused.class, refused -> {
            assertThat(refused.refusal().sqlState()).isEqualTo(sqlState);
            assertThat(refused.refusal().message()).startsWith(code + ":");
        });
    }
}
