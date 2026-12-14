package io.github.skyglass.ddc.gateway.bdd.statementintake.declareeachschemasconfiguration;

import static org.assertj.core.api.Assertions.assertThat;

import java.sql.Connection;
import java.sql.ResultSet;
import java.sql.ResultSetMetaData;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;

import org.springframework.jdbc.core.simple.JdbcClient;

import io.cucumber.java.After;
import io.cucumber.java.en.Given;
import io.cucumber.java.en.Then;
import io.github.skyglass.ddc.gateway.bdd.statementintake.TellerDatabase;

/**
 * The steps that the scenarios of {@code schema-declarer} and {@code schema-lister} share: the DBA's roles and schema,
 * a role's session through the gateway, the answer of its last statement, and the declarations it left, which are
 * removed afterwards.
 */
public class DeclaredSchemasSteps {
    /** The reference the teller's sessions log in to. */
    public static final String REWIND_BANK = "rewind-bank";
    private static final Set<String> SCHEMAS = Set.of("accounts", "reporting");

    private final TellerDatabase teller = new TellerDatabase();
    private final JdbcClient jdbc;
    private boolean created;
    private boolean returnedRows;
    private SQLException error;
    private final List<String> columns = new ArrayList<>();
    private final List<List<String>> rows = new ArrayList<>();

    DeclaredSchemasSteps(final JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    @After
    public void removeTheDatabaseAndTheDeclarations() {
        this.jdbc.sql("DELETE FROM ddc.ddc_gateway_schema_audit WHERE schema_name IN (:schemas)")
                .param("schemas", SCHEMAS).update();
        this.jdbc.sql("DELETE FROM ddc.ddc_gateway_schema WHERE schema_name IN (:schemas)").param("schemas", SCHEMAS)
                .update();
        if (this.created) {
            this.teller.dropAll();
        }
    }

    @Given("the DBA created role {string} with a password, and schema {string} owned by {string}")
    public void theDbaCreatedTheTellersSchema(final String role, final String schema, final String owner) {
        assertThat(List.of(role, schema, owner)).containsExactly(TellerDatabase.ROLE, "accounts",
                TellerDatabase.ROLE);
        this.created = true;
        this.teller.createRole();
        this.teller.createOwnedSchema();
    }

    @Given("the teller is logged in through the gateway on database {string}")
    public void theTellerIsLoggedIn(final String database) throws SQLException {
        assertThat(database).isEqualTo(REWIND_BANK);
        try (Connection session = this.teller.throughTheGateway(REWIND_BANK, "")) {
            assertThat(session.isValid(5)).isTrue();
        }
    }

    @Given("the teller declared schema {string}")
    public void theTellerDeclared(final String schema) {
        run(TellerDatabase.ROLE, false, "CREATE GATEWAY SCHEMA " + schema);
        assertThat((Throwable) this.error).isNull();
    }

    /** @return the DBA fixture of the scenario */
    public TellerDatabase teller() {
        return this.teller;
    }

    /** @return the configuration database */
    public JdbcClient jdbc() {
        return this.jdbc;
    }

    /**
     * Runs one statement in a new session of the role through the gateway, as a prepared statement of the extended
     * protocol, and keeps its answer.
     *
     * @param role          the role that logs in
     * @param inTransaction whether the statement runs inside a transaction, which is rolled back
     * @param sql           the statement
     */
    public void run(final String role, final boolean inTransaction, final String sql) {
        this.returnedRows = false;
        this.error = null;
        this.columns.clear();
        this.rows.clear();
        try (Connection session = this.teller.throughTheGateway(role, REWIND_BANK, "");
                Statement statement = session.createStatement()) {
            session.setAutoCommit(!inTransaction);
            this.returnedRows = statement.execute(sql);
            if (this.returnedRows) {
                keep(statement.getResultSet());
            }
            if (inTransaction) {
                session.rollback();
            }
        } catch (final SQLException exception) {
            this.error = exception;
        }
    }

    private void keep(final ResultSet result) throws SQLException {
        final ResultSetMetaData metaData = result.getMetaData();
        for (int column = 1; column <= metaData.getColumnCount(); column++) {
            this.columns.add(metaData.getColumnName(column));
        }
        while (result.next()) {
            final List<String> row = new ArrayList<>();
            for (int column = 1; column <= metaData.getColumnCount(); column++) {
                row.add(result.getString(column));
            }
            this.rows.add(row);
        }
    }

    /** @return the error of the last statement, or {@code null} */
    public SQLException error() {
        return this.error;
    }

    /** @return the columns of the last statement's result */
    public List<String> columns() {
        return this.columns;
    }

    /** @return the rows of the last statement's result */
    public List<List<String>> rows() {
        return this.rows;
    }

    @Then("the statement completes, with no rows")
    public void theStatementCompletes() {
        assertThat((Throwable) this.error).isNull();
        assertThat(this.returnedRows).isFalse();
    }

    @Then("the statement is refused with SQLSTATE {string} and an error code naming schema {string}")
    public void theStatementIsRefusedNaming(final String sqlState, final String schema) {
        assertThat((Throwable) this.error).isNotNull();
        assertThat(this.error.getSQLState()).isEqualTo(sqlState);
        assertThat(this.error.getMessage()).containsPattern("E-DDC-\\d+").contains("'" + schema + "'");
    }

    @Then("schema {string} has no declaration and no audit row")
    public void schemaHasNoDeclaration(final String schema) {
        assertThat(this.jdbc.sql("SELECT count(*) FROM ddc.ddc_gateway_schema WHERE schema_name = :schema")
                .param("schema", schema).query(Integer.class).single()).isZero();
        assertThat(this.jdbc.sql("SELECT count(*) FROM ddc.ddc_gateway_schema_audit WHERE schema_name = :schema")
                .param("schema", schema).query(Integer.class).single()).isZero();
    }

    @Then("schema {string} is declared as {string} on reference {string} by {string}, with its audit row")
    public void schemaIsDeclared(final String schema, final String mode, final String reference,
            final String role) {
        assertThat(this.jdbc.sql("SELECT mode || ' ' || reference || ' ' || declared_by FROM ddc.ddc_gateway_schema "
                + "WHERE schema_name = :schema").param("schema", schema).query(String.class).single())
                .isEqualTo(mode + " " + reference + " " + role);
        assertThat(this.jdbc.sql("SELECT changed_by || ' ' || coalesce(mode_before, '-') || ' ' || mode_after || ' ' "
                + "|| reference_after FROM ddc.ddc_gateway_schema_audit WHERE schema_name = :schema")
                .param("schema", schema).query(String.class).list())
                .containsExactly(role + " - " + mode + " " + reference);
    }
}
