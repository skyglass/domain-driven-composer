package net.skycomposer.sgc.gateway.bdd.writeintake.intakevalidation.intakevalidator;

import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;

import java.sql.Connection;
import java.sql.SQLException;
import java.sql.Statement;
import java.time.Duration;
import java.util.Map;

import org.springframework.core.env.Environment;

import io.cucumber.java.en.Given;
import io.cucumber.java.en.Then;
import io.cucumber.java.en.When;
import net.skycomposer.sgc.gateway.bdd.statementintake.passstatementsthroughunchanged.statementforwarder.StatementForwarderUseCaseAcceptanceTest;
import net.skycomposer.sgc.database.spi.SchemaGrants;
import net.skycomposer.sgc.gateway.access.application.port.GrantCatalog;
import net.skycomposer.sgc.gateway.access.application.port.GrantSnapshots;
import net.skycomposer.sgc.gateway.writeintake.application.port.CatalogStructures;
import net.skycomposer.sgc.gateway.writeintake.domain.StructureLookup;
import net.skycomposer.sgc.testsupport.SharedTestDatabase;
import io.micrometer.core.instrument.Counter;
import io.micrometer.core.instrument.MeterRegistry;

/**
 * The glue of {@code intake-validator}: Rewind Bank's teller sends writes of the buffered schema {@code transfers}
 * through the gateway's protocol connector, and the same writes directly to PostgreSQL, which must refuse them alike.
 */
public class IntakeValidatorUseCaseAcceptanceTest {
    private static final String REWIND_BANK = "rewind-bank";
    private static final String MAX_DEPTH = "sgc.gateway.intake.max-expression-depth";

    private final StatementForwarderUseCaseAcceptanceTest forwarder;
    private final MeterRegistry registry;
    private final CatalogStructures structures;
    private final Environment environment;
    private SQLException refusal;
    private String sent;
    private String cached;
    private double readsBefore;
    private final Map<String, Double> refusalsBefore = new java.util.HashMap<>();
    private final Map<String, Double> analysesBefore = new java.util.HashMap<>();

    private final GrantCatalog grantCatalog;
    private final GrantSnapshots grantSnapshots;

    IntakeValidatorUseCaseAcceptanceTest(final StatementForwarderUseCaseAcceptanceTest forwarder,
            final MeterRegistry registry, final CatalogStructures structures, final Environment environment,
            final GrantCatalog grantCatalog, final GrantSnapshots grantSnapshots) {
        this.grantCatalog = grantCatalog;
        this.grantSnapshots = grantSnapshots;
        this.forwarder = forwarder;
        this.registry = registry;
        this.structures = structures;
        this.environment = environment;
    }

    /**
     * The DBA created the JVM's catalog login by the user guide's setup before the gateway started
     * ({@code TestProtocolConnector}); the gateway forgets what earlier scenarios cached and reads with it, and its
     * grant snapshot of {@code transfers} shows the grants of this scenario's roles, not those of an earlier one.
     */
    // [itest -> dsn~catalog-login-without-data-rights~1]
    @Given("the DBA gave the gateway the catalog login of reference {string}")
    public void theDbaGaveTheCatalogLogin(final String reference) throws Exception {
        assertThat(reference).isEqualTo(REWIND_BANK);
        this.structures.forget(REWIND_BANK, java.util.Set.of("accounts", "transfers"));
        cache("accounts.account");
        final SchemaGrants grants = this.grantCatalog.read(REWIND_BANK, "transfers").orElseThrow();
        this.grantSnapshots.recordGrants(REWIND_BANK, grants, java.time.Instant.now());
        await().atMost(Duration.ofSeconds(10)).pollInterval(Duration.ofMillis(20)).until(() -> this.grantSnapshots
                .snapshot(REWIND_BANK, "transfers").filter(snapshot -> snapshot.grants().equals(grants)).isPresent());
    }

    @Given("the gateway cached the structure of {string}")
    public void theGatewayCachedTheStructureOf(final String relation) {
        cache(relation);
        this.cached = relation;
        this.readsBefore = reads(relation);
    }

    @Given("the DBA added the column {string} to {string} directly")
    public void theDbaAddedTheColumn(final String column, final String relation) {
        asTheDba("ALTER TABLE " + relation + " ADD COLUMN " + column);
    }

    @Given("the DBA created the table {string}")
    public void theDbaCreatedTheTable(final String table) throws SQLException {
        asTheDba("CREATE TABLE " + table);
        // the DBA grants the apply login the writes of the new table too, as a buffered schema needs
        SharedTestDatabase.applySetup("apply-login-grants", Map.of("SCHEMA", table.substring(0, table.indexOf('.')),
                "ROLE", net.skycomposer.sgc.gateway.TestProtocolConnector.APPLY_USER));
    }

    // [at -> scn~write-intake.intake-validator-refuses-an-unknown-table~1]
    // [at -> scn~write-intake.intake-validator-refuses-an-unknown-column~2]
    // [at -> scn~write-intake.intake-validator-accepts-a-column-added-after-caching~2]
    // [at -> scn~write-intake.intake-validator-refuses-an-unknown-function~1]
    // [at -> scn~write-intake.intake-validator-refuses-an-ambiguous-column~1]
    // [at -> scn~write-intake.intake-validator-passes-what-it-cannot-judge~1]
    // [at -> scn~write-intake.intake-validator-refuses-an-expression-its-column-cannot-take~1]
    // [at -> scn~write-intake.intake-validator-refuses-a-literal-its-column-cannot-read~1]
    @When("the teller sends {string} through the gateway")
    public void theTellerSends(final String sql) throws SQLException {
        send(sql);
    }

    // [at -> scn~write-intake.intake-validator-refuses-a-statement-nested-too-deeply~1]
    @When("the teller sends a SELECT on {string} nested {int} level(s) deeper than {string} through the gateway")
    public void theTellerSendsANestedSelect(final String relation, final int deeper, final String property)
            throws SQLException {
        assertThat(property).isEqualTo(MAX_DEPTH);
        final int depth = this.environment.getRequiredProperty(MAX_DEPTH, Integer.class) + deeper;
        send("SELECT * FROM " + relation + " WHERE id = " + "(".repeat(depth) + "1" + ")".repeat(depth));
    }

    @Then("the gateway refuses it with SQLSTATE {string} naming {string}")
    public void theGatewayRefusesIt(final String sqlState, final String name) {
        assertThat((Throwable) this.refusal).as("the gateway's answer to %s", this.sent).isNotNull();
        assertThat(this.refusal.getSQLState()).as(this.refusal.getMessage()).isEqualTo(sqlState);
        assertThat(this.refusal.getMessage()).contains("E-SGC-").contains(name);
    }

    @Then("PostgreSQL refuses the same statement directly with SQLSTATE {string}")
    public void postgresqlRefusesTheSameStatement(final String sqlState) throws SQLException {
        try (Connection direct = this.forwarder.teller().directly(); Statement statement = direct.createStatement()) {
            direct.setAutoCommit(false);
            final SQLException direct42 = catchSqlException(() -> statement.execute(this.sent));
            direct.rollback();
            assertThat((Throwable) direct42).as("PostgreSQL's answer to %s", this.sent).isNotNull();
            assertThat(direct42.getSQLState()).as(direct42.getMessage()).isEqualTo(sqlState);
        }
    }

    // [at -> scn~write-intake.intake-validator-parses-a-statement-text-once~1]
    @When("the teller sends an update of {string} it has not sent before through the gateway {int} times in one session")
    public void theTellerSendsSeveralTimes(final String relation, final int times) throws SQLException {
        final String sql = "UPDATE " + relation + " SET amount = 3 WHERE id = "
                + java.util.concurrent.ThreadLocalRandom.current().nextInt(1_000_000, Integer.MAX_VALUE);
        this.sent = sql;
        try (Connection connection = this.forwarder.teller().throughTheGateway(REWIND_BANK, "");
                Statement statement = connection.createStatement()) {
            for (final String result : java.util.List.of("hit", "miss")) {
                this.analysesBefore.put(result, analyses(result));
            }
            for (int time = 0; time < times; time++) {
                this.refusal = catchSqlException(() -> statement.execute(sql));
            }
        }
    }

    @Then("the counter {string} with result {string} rose by {int}")
    public void theAnalysisCounterRose(final String counter, final String result, final int by) {
        assertThat(counter).isEqualTo("sgc.intake.analysis.cache");
        assertThat(analyses(result) - this.analysesBefore.getOrDefault(result, 0.0)).isEqualTo(by);
    }

    @Then("the refusal does not contain {string}")
    public void theRefusalDoesNotContain(final String value) {
        assertThat((Throwable) this.refusal).isNotNull();
        assertThat(this.refusal.getMessage()).doesNotContain(value);
    }

    @Then("the counter {string} with check {string} rose by {int}")
    public void theCounterRose(final String counter, final String check, final int by) {
        assertThat(counter).isEqualTo("sgc.intake.refused");
        assertThat(refusals(check) - this.refusalsBefore.getOrDefault(check, 0.0)).isEqualTo(by);
    }

    @Then("the gateway read the structure of {string} again once")
    public void theGatewayReadTheStructureAgainOnce(final String relation) {
        assertThat(relation).isEqualTo(this.cached);
        assertThat(reads(relation) - this.readsBefore).isEqualTo(1);
    }

    @Then("the statement passes the intake checks")
    public void theStatementPassesTheIntakeChecks() {
        assertThat((Throwable) this.refusal).as("the gateway's answer to %s", this.sent).isNull();
    }

    @Then("the intake checks pass it, and the grant check refuses it with SQLSTATE {string} and error code {string}")
    public void theIntakeChecksPassIt(final String sqlState, final String code) {
        assertThat((Throwable) this.refusal).as("the gateway's answer to %s", this.sent).isNotNull();
        assertThat(this.refusal.getSQLState()).as(this.refusal.getMessage()).isEqualTo(sqlState);
        assertThat(this.refusal.getMessage()).as("no structure check refused it").startsWith("ERROR: " + code + ":");
    }

    private void send(final String sql) throws SQLException {
        this.sent = sql;
        for (final String check : java.util.List.of("unknown-table", "unknown-column", "unknown-function",
                "ambiguous-column", "nesting", "type", "value")) {
            this.refusalsBefore.put(check, refusals(check));
        }
        try (Connection connection = this.forwarder.teller().throughTheGateway(REWIND_BANK, "");
                Statement statement = connection.createStatement()) {
            this.refusal = catchSqlException(() -> statement.execute(sql));
        }
    }

    /** Waits until the gateway read the relation's structure with the catalog login, as a cached structure. */
    private void cache(final String relation) {
        final String[] parts = relation.split("\\.");
        await().atMost(Duration.ofSeconds(10)).until(() -> this.structures.view(REWIND_BANK)
                .relation(parts[0], parts[1]) instanceof StructureLookup.Found);
    }

    private double reads(final String relation) {
        final Counter counter = this.registry.find("sgc.intake.structure.reads").tags("reference", REWIND_BANK,
                "relation", relation).counter();
        return counter == null ? 0 : counter.count();
    }

    private double analyses(final String result) {
        final Counter counter = this.registry.find("sgc.intake.analysis.cache")
                .tag("result", result).counter();
        return counter == null ? 0 : counter.count();
    }

    private double refusals(final String check) {
        final Counter counter = this.registry.find("sgc.intake.refused").tags("check", check).counter();
        return counter == null ? 0 : counter.count();
    }

    private static SQLException catchSqlException(final SqlAction action) {
        try {
            action.run();
            return null;
        } catch (final SQLException exception) {
            return exception;
        }
    }

    private static void asTheDba(final String... statements) {
        try (Connection connection = SharedTestDatabase.asDba(); Statement statement = connection.createStatement()) {
            for (final String sql : statements) {
                statement.execute(sql);
            }
        } catch (final SQLException exception) {
            throw new IllegalStateException(exception);
        }
    }

    @FunctionalInterface
    private interface SqlAction {
        void run() throws SQLException;
    }
}
