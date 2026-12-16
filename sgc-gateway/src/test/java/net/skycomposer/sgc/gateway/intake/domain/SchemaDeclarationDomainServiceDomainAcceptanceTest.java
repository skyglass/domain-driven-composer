package net.skycomposer.sgc.gateway.intake.domain;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Instant;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;

import io.cucumber.datatable.DataTable;
import io.cucumber.java.en.Given;
import io.cucumber.java.en.Then;
import io.cucumber.java.en.When;

/**
 * The rules of {@link SchemaDeclarationDomainService} ({@code dom~schema-declaration-domain-service~1}), on domain
 * objects and without Spring.
 */
public class SchemaDeclarationDomainServiceDomainAcceptanceTest {
    private final SchemaDeclarationDomainService rules = new SchemaDeclarationDomainService();
    private final List<SchemaDeclaration> declarations = new ArrayList<>();
    private final Set<String> usable = new HashSet<>();
    private String role = "";
    private ClientSession session;
    private boolean inTransaction;
    private Refusal refusal;
    private SchemaListing listing;

    @Given("a client session of role {string} on reference {string}")
    public void aClientSession(final String sessionRole, final String reference) {
        this.role = sessionRole;
        this.session = new ClientSession(reference, "public");
    }

    @Given("the session is outside a transaction")
    public void theSessionIsOutsideATransaction() {
        this.inTransaction = false;
    }

    @Given("the session is inside a transaction")
    public void theSessionIsInsideATransaction() {
        this.inTransaction = true;
    }

    @Given("these declarations and registrations:")
    public void theseDeclarations(final DataTable table) {
        table.asMaps().forEach(row -> {
            this.declarations.add(new SchemaDeclaration(new SchemaConfiguration(row.get("schema"),
                    SchemaMode.valueOf(row.get("mode")), row.get("reference")), row.get("declared by"),
                    Instant.EPOCH));
            if ("yes".equals(row.get("the role may use it"))) {
                this.usable.add(row.get("schema"));
            }
        });
    }

    // [at -> scn~domain-schema-declaration-domain-service_refuses-a-removed-declaration-statement~1]
    @When("the session sends the removed statement {string}")
    public void theSessionSendsTheRemovedStatement(final String statement) {
        this.refusal = this.rules.refuse(new GatewayStatement.Removed(statement));
    }

    // [at -> scn~domain-schema-declaration-domain-service_lists-the-sessions-reference-and-what-its-role-may-use~1]
    // [at -> scn~domain-schema-declaration-domain-service_names-the-declarer-only-to-itself~1]
    @When("the session lists them")
    public void theSessionListsThem() {
        final Set<String> candidates = this.rules.candidates(this.declarations, this.session);
        final Set<String> answered = new HashSet<>(this.usable);
        answered.retainAll(candidates);
        this.listing = this.rules.list(this.declarations, this.session,
                new SessionFacts(this.role, this.inTransaction, answered));
    }

    // [at -> scn~domain-schema-declaration-domain-service_refuses-a-listing-inside-a-transaction~1]
    @When("the session lists the declarations and registrations")
    public void theSessionListsTheDeclarations() {
        theSessionListsThem();
        this.refusal = this.listing instanceof SchemaListing.Refused(final Refusal refused) ? refused : null;
    }

    @Then("it is refused with SQLSTATE {string} and error code {string}, whose mitigation says that a schema needs no declaration")
    public void itIsRefusedAsRemoved(final String sqlState, final String code) {
        itIsRefused(sqlState, code);
        assertThat(this.refusal.message()).contains("a schema needs no declaration")
                .contains("Ask the DBA to create the schema");
    }

    @Then("it is refused with SQLSTATE {string} and error code {string}")
    public void itIsRefused(final String sqlState, final String code) {
        assertThat(this.refusal).isNotNull();
        assertThat(this.refusal.sqlState()).isEqualTo(sqlState);
        assertThat(this.refusal.message()).startsWith(code + ":");
    }

    @Then("it sees the schemas {string}")
    public void itSeesTheSchemas(final String schemas) {
        assertThat(listed()).extracting(listed -> listed.configuration().schema())
                .containsExactly(schemas.split(", "));
    }

    @Then("schema {string} is listed as declared by {string}, and schema {string} without its declarer")
    public void theDeclarerIsNamedOnlyToItself(final String own, final String declaredBy, final String other) {
        assertThat(listed()).satisfiesExactly(
                first -> assertThat(first.configuration().schema() + " " + first.declaredBy())
                        .isEqualTo(own + " " + Optional.of(declaredBy)),
                second -> assertThat(second.configuration().schema() + " " + second.declaredBy())
                        .isEqualTo(other + " " + Optional.empty()));
    }

    private List<ListedSchema> listed() {
        assertThat(this.listing).isInstanceOf(SchemaListing.Listed.class);
        return ((SchemaListing.Listed) this.listing).schemas();
    }
}
