package io.github.skyglass.ddc.composer.bdd.composition.generatethetablesofanaggregate.aggregatetablegenerator;

import static org.assertj.core.api.Assertions.assertThat;

import io.cucumber.java.en.Given;
import io.cucumber.java.en.Then;
import io.cucumber.java.en.When;

/**
 * The glue of {@code aggregate-table-generator}: the developer's annotated aggregate is built with the composer's
 * annotation processor and the chosen database plugin, which generate its migration through
 * {@code AggregateTableGeneratorUseCase}. {@code PostgresqlDialectIT} runs the migration on PostgreSQL.
 */
public class AggregateTableGeneratorUseCaseAcceptanceTest {
    private final AggregateTableGeneratorUseCaseFixture fixture = new AggregateTableGeneratorUseCaseFixture();
    private String table = "";

    @Given("the domain schema of aggregate {string} with field {string} of type {string}")
    public void theDomainSchemaOfAnAggregate(final String aggregate, final String field, final String type) {
        this.fixture.aggregate(aggregate, field, type);
    }

    @Given("the database plugin {string} is chosen")
    public void theDatabasePluginIsChosen(final String plugin) {
        this.fixture.database(plugin);
    }

    @Given("no database plugin is chosen")
    public void noDatabasePluginIsChosen() {
        // the fixture chooses no plugin until a step does
    }

    // [at -> scn~composition.aggregate-table-generator-generates-the-event-state-and-outbox-tables~1]
    // [at -> scn~composition.aggregate-table-generator-maps-every-domain-type-to-a-column-type~1]
    // [at -> scn~composition.aggregate-table-generator-refuses-a-build-without-a-database-plugin~1]
    @When("the build generates the migrations")
    public void theBuildGeneratesTheMigrations() {
        this.fixture.build();
    }

    @Then("the migration of {string} creates the event table {string} partitioned by the time an event is recorded")
    public void theMigrationCreatesTheEventTable(final String aggregate, final String table) {
        this.table = this.fixture.migration(aggregate);
        assertThat(this.table).contains("CREATE TABLE " + table + " (")
                .contains("PRIMARY KEY (stream_id, version, recorded_at)\n) PARTITION BY RANGE (recorded_at);")
                .contains("CREATE TABLE " + table + "_default PARTITION OF " + table + " DEFAULT;");
    }

    @Then("it creates the state table {string} with column {string} of type {string} and a validity period")
    public void itCreatesTheStateTable(final String table, final String column, final String type) {
        assertThat(this.table).contains("CREATE TABLE " + table + " (").contains("    " + column + " " + type + ",")
                .contains("    valid tstzrange NOT NULL,").contains("EXCLUDE USING gist (id WITH =, valid WITH &&)");
    }

    @Then("it creates the stream table {string} that keeps one version per stream")
    public void itCreatesTheStreamTable(final String table) {
        assertThat(this.table).contains("CREATE TABLE " + table + " (\n    stream_id text PRIMARY KEY,");
    }

    @Then("it creates the idempotency table {string}")
    public void itCreatesTheIdempotencyTable(final String table) {
        assertThat(this.table).contains("CREATE TABLE " + table + " (\n    idempotency_key text PRIMARY KEY,");
    }

    @Then("it creates the outbox {string}")
    public void itCreatesTheOutbox(final String table) {
        assertThat(this.table).contains("CREATE TABLE " + table + " (").contains("    channel text NOT NULL,");
    }

    @Then("the state table {string} has column {string} of type {string}")
    public void theStateTableHasTheColumn(final String table, final String column, final String type) {
        final String migration = this.fixture.migration(table.replaceAll("_state$", ""));
        final String state = migration.substring(migration.indexOf("CREATE TABLE " + table + " ("));
        assertThat(state.substring(0, state.indexOf(");"))).contains("    " + column + " " + type + ",");
    }

    @Then("the build fails with error code {string} that lists the available database plugins")
    public void theBuildFailsWithTheErrorCode(final String code) {
        assertThat(this.fixture.compilation().succeeded()).isFalse();
        assertThat(this.fixture.compilation().errors()).singleElement().asString().startsWith(code + ": ")
                .contains("available: postgresql", "-Addc.database=<name>");
    }

    @Then("no migration is written")
    public void noMigrationIsWritten() {
        assertThat(this.fixture.compilation().migrations()).isEmpty();
        assertThat(this.fixture.compilation().schema()).isEmpty();
    }
}
