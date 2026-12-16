package net.skycomposer.sgc.gateway.bdd.statementintake.passstatementsthroughunchanged.statementforwarder;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.ByteArrayOutputStream;
import java.io.OutputStream;
import java.io.PrintStream;
import java.nio.charset.StandardCharsets;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;

import org.springframework.jdbc.core.simple.JdbcClient;

import io.cucumber.java.After;
import io.cucumber.java.en.Given;
import io.cucumber.java.en.Then;
import io.cucumber.java.en.When;
import net.skycomposer.sgc.gateway.TestProtocolConnector;
import net.skycomposer.sgc.gateway.bdd.statementintake.TellerDatabase;
import net.skycomposer.sgc.testsupport.Canary;
import net.skycomposer.sgc.testsupport.SharedTestDatabase;
import io.micrometer.core.instrument.MeterRegistry;
import io.micrometer.core.instrument.search.Search;
import net.skycomposer.sgc.gateway.BufferedRegistrations;

/**
 * The glue of {@code statement-forwarder}: Rewind Bank's teller runs statements through the gateway's protocol
 * connector with the PostgreSQL JDBC driver, and compares them with the same statements run directly.
 */
public class StatementForwarderUseCaseAcceptanceTest {
    private static final String REWIND_BANK = "rewind-bank";

    private final TellerDatabase teller = new TellerDatabase();
    private final MeterRegistry registry;
    private Connection session;
    private String result;
    private SQLException error;
    private String console = "";
    private String lastSql;
    private boolean created;

    private final JdbcClient jdbc;
    private final BufferedRegistrations registrations;

    StatementForwarderUseCaseAcceptanceTest(final MeterRegistry registry, final JdbcClient jdbc,
            final BufferedRegistrations registrations) {
        this.registry = registry;
        this.jdbc = jdbc;
        this.registrations = registrations;
    }

    /** @return the teller's database of this scenario, whose role and password the DBA created */
    public TellerDatabase teller() {
        return this.teller;
    }

    /**
     * Drops the teller's database after the other hooks let the apply go on: first the apply catches up, for at most a
     * few seconds, then the schemas go and their registrations end, so no later scenario's apply waits behind this
     * one's writes.
     */
    @After(order = 1)
    public void dropTheTellersDatabase() throws SQLException {
        if (this.session != null) {
            this.session.close();
        }
        if (this.created) {
            waitForTheApply();
            this.teller.dropAll();
            this.registrations.registered().forEach((reference, schemas) -> schemas.stream()
                    .filter(TellerDatabase.SCHEMAS::contains)
                    .forEach(schema -> this.registrations.end(reference, schema, "test cleanup")));
        }
    }

    private void waitForTheApply() {
        try {
            org.awaitility.Awaitility.await().atMost(java.time.Duration.ofSeconds(5))
                    .pollInterval(java.time.Duration.ofMillis(50)).until(() -> Search.in(this.registry)
                            .name("sgc.buffer.backlog").gauges().stream().allMatch(gauge -> gauge.value() == 0));
        } catch (final org.awaitility.core.ConditionTimeoutException _) {
            // a scenario that keeps a backlog on purpose leaves it to the apply of the next ones
        }
    }

    @Given("the DBA created role {string} with a password and its grants on schemas {string} and {string}")
    public void theDbaCreatedTheTellersRole(final String role, final String accounts, final String transfers) {
        assertThat(role).isEqualTo(TellerDatabase.ROLE);
        assertThat(accounts + "," + transfers).isEqualTo("accounts,transfers");
        this.created = true;
        this.teller.createRole();
        this.teller.createSchemas();
    }

    @Given("table {string} holds {int} rows")
    public void tableHoldsRows(final String table, final int rows) {
        this.teller.fill(table, rows);
    }

    // [at -> scn~statement-intake.statement-forwarder-returns-the-same-result-as-the-database~1]
    // [at -> scn~statement-intake.statement-forwarder-returns-the-databases-error-unchanged~1]
    // [at -> scn~statement-intake.statement-forwarder-refuses-a-route-not-served-yet-as-a-database-error~1]
    @When("the teller runs {string} through the gateway")
    public void theTellerRuns(final String sql) throws SQLException {
        run(sql);
    }

    // [at -> scn~statement-intake.statement-forwarder-routes-an-unqualified-statement-by-the-search-path~1]
    @When("the teller runs {string} and then {string} through the gateway")
    public void theTellerRunsTwo(final String first, final String second) throws SQLException {
        run(first);
        assertThat((Throwable) this.error).isNull();
        run(second);
    }

    // [at -> scn~statement-intake.statement-forwarder-keeps-a-transaction-across-statements~1]
    @When("the teller begins a transaction, inserts a row into {string}, and rolls back through the gateway")
    public void theTellerRollsBack(final String table) throws SQLException {
        try (Connection connection = this.teller.throughTheGateway(REWIND_BANK, "");
                Statement statement = connection.createStatement()) {
            connection.setAutoCommit(false);
            statement.executeUpdate("INSERT INTO " + table + " (id) VALUES (1000)");
            connection.rollback();
        }
    }

    // [at -> scn~statement-intake.statement-forwarder-reaches-the-reference-the-database-parameter-names~1]
    @When("the teller connects through the gateway to database {string} and runs {string}")
    public void theTellerConnectsTo(final String database, final String sql) throws SQLException {
        this.session = this.teller.throughTheGateway(database, "");
        execute(sql);
    }

    // [at -> scn~statement-intake.statement-forwarder-keeps-a-secret-in-a-statement-out-of-every-output~1]
    @When("the teller runs {string} with a canary and {string} of the canary through the gateway")
    public void theTellerRunsACanary(final String alterRole, final String select) throws SQLException {
        final PrintStream out = System.out;
        final PrintStream err = System.err;
        final ByteArrayOutputStream captured = new ByteArrayOutputStream();
        try (Canary canary = Canary.watch()) {
            System.setOut(new PrintStream(new Tee(out, captured), true, StandardCharsets.UTF_8));
            System.setErr(new PrintStream(new Tee(err, captured), true, StandardCharsets.UTF_8));
            run(alterRole + " '" + Canary.VALUE + "'");
            assertThat((Throwable) this.error).isNull();
            run(select + " '" + Canary.VALUE + "'");
            assertThat(this.result).isEqualTo(Canary.VALUE);
            this.console = captured.toString(StandardCharsets.UTF_8);
            canary.assertAbsent(this.registry.getMeters().stream().map(meter -> meter.getId().toString()).toList());
        } finally {
            System.setOut(out);
            System.setErr(err);
        }
    }

    // [at -> scn~statement-intake.statement-forwarder-runs-rewind-banks-transfer-in-one-transaction~1]
    @When("the teller opens account {int}, deposits {int}, and transfers {int} to account {int} in one transaction through the gateway")
    public void theTellerTransfers(final int from, final int deposit, final int amount, final int to)
            throws SQLException {
        try (Connection connection = this.teller.throughTheGateway(REWIND_BANK, "");
                PreparedStatement open = connection.prepareStatement(
                        "INSERT INTO accounts.account (id, balance) VALUES (?, 0)");
                PreparedStatement move = connection.prepareStatement(
                        "UPDATE accounts.account SET balance = balance + ? WHERE id = ?");
                PreparedStatement recordTransfer = connection.prepareStatement(
                        "INSERT INTO transfers.transfer (id, amount) VALUES (?, ?)")) {
            connection.setAutoCommit(false);
            for (final int account : new int[] { from, to }) {
                open.setInt(1, account);
                open.executeUpdate();
            }
            for (final int[] change : new int[][] { { deposit, from }, { -amount, from }, { amount, to } }) {
                move.setInt(1, change[0]);
                move.setInt(2, change[1]);
                move.executeUpdate();
            }
            recordTransfer.setInt(1, 1);
            recordTransfer.setInt(2, amount);
            recordTransfer.executeUpdate();
            connection.commit();
        }
    }

    @Then("account {int} holds {int}, account {int} holds {int}, and the transfer is recorded, as the database shows directly")
    public void theAccountsHold(final int first, final int firstBalance, final int second, final int secondBalance)
            throws SQLException {
        try (Connection direct = this.teller.directly(); Statement statement = direct.createStatement();
                ResultSet rows = statement.executeQuery("SELECT (SELECT balance FROM accounts.account WHERE id = "
                        + first + "), (SELECT balance FROM accounts.account WHERE id = " + second
                        + "), (SELECT count(*) FROM transfers.transfer)")) {
            rows.next();
            assertThat(rows.getInt(1)).isEqualTo(firstBalance);
            assertThat(rows.getInt(2)).isEqualTo(secondBalance);
            assertThat(rows.getInt(3)).isEqualTo(1);
        }
    }

    @Then("the result is {int}, as when the teller connects to the database directly")
    public void theResultIsAsDirectly(final int expected) throws SQLException {
        assertThat((Throwable) this.error).isNull();
        assertThat(this.result).isEqualTo(String.valueOf(expected));
        try (Connection direct = this.teller.directly(); Statement statement = direct.createStatement();
                ResultSet rows = statement.executeQuery(this.lastSql)) {
            rows.next();
            assertThat(rows.getString(1)).isEqualTo(this.result);
        }
    }

    @Then("the error has the database's SQLSTATE {string} and message, as when the teller connects directly")
    public void theErrorIsTheDatabases(final String sqlState) throws SQLException {
        assertThat((Throwable) this.error).isNotNull();
        assertThat(this.error.getSQLState()).isEqualTo(sqlState);
        try (Connection direct = this.teller.directly(); Statement statement = direct.createStatement()) {
            statement.execute(this.lastSql);
        } catch (final SQLException directError) {
            assertThat(this.error.getMessage()).isEqualTo(directError.getMessage());
        }
    }

    @Then("table {string} still holds {int} rows")
    public void tableStillHolds(final String table, final int rows) throws SQLException {
        try (Connection direct = this.teller.directly(); Statement statement = direct.createStatement();
                ResultSet count = statement.executeQuery("SELECT count(*) FROM " + table)) {
            count.next();
            assertThat(count.getInt(1)).isEqualTo(rows);
        }
    }

    @Then("the error has SQLSTATE {string} and a message with error code {string} and its mitigation")
    public void theErrorHasTheGatewaysCode(final String sqlState, final String code) {
        assertThat((Throwable) this.error).isNotNull();
        assertThat(this.error.getSQLState()).isEqualTo(sqlState);
        assertThat(this.error.getMessage()).contains(code + ":").contains("Write to a schema without a replicable declaration");
    }

    @Then("the teller's next statement {string} in the same session returns {int}")
    public void theNextStatementReturns(final String sql, final int expected) {
        execute(sql);
        assertThat((Throwable) this.error).isNull();
        assertThat(this.result).isEqualTo(String.valueOf(expected));
    }

    @Then("the error has SQLSTATE {string} and a message with error code {string} naming schema {string}")
    public void theErrorNamesTheSchema(final String sqlState, final String code, final String schema) {
        theErrorHasTheGatewaysCode(sqlState, code);
        assertThat(this.error.getMessage()).contains("schema '" + schema + "'");
    }

    @Then("the result is the database of reference {string}")
    public void theResultIsTheReferencesDatabase(final String reference) {
        assertThat(this.result).isEqualTo(REWIND_BANK.equals(reference)
                ? SharedTestDatabase.container().getDatabaseName()
                : TestProtocolConnector.DEFAULT_REFERENCE_DATABASE);
    }

    @Then("the canary appears in no log line, console output, or metric of the gateway")
    public void theCanaryAppearsNowhere() {
        assertThat(this.console).doesNotContain(Canary.VALUE);
    }

    private void run(final String sql) throws SQLException {
        if (this.session == null) {
            this.session = this.teller.throughTheGateway(REWIND_BANK, "");
        }
        execute(sql);
    }

    private void execute(final String sql) {
        this.lastSql = sql;
        this.result = null;
        this.error = null;
        try (Statement statement = this.session.createStatement()) {
            if (statement.execute(sql)) {
                try (ResultSet rows = statement.getResultSet()) {
                    this.result = rows.next() ? rows.getString(1) : null;
                }
            }
        } catch (final SQLException exception) {
            this.error = exception;
        }
    }

    /** Writes to the console and to the captured output. */
    private static final class Tee extends OutputStream {
        private final OutputStream console;
        private final OutputStream captured;

        Tee(final OutputStream console, final OutputStream captured) {
            this.console = console;
            this.captured = captured;
        }

        @Override
        public void write(final int value) throws java.io.IOException {
            this.console.write(value);
            this.captured.write(value);
        }

        @Override
        public void write(final byte[] bytes, final int offset, final int length) throws java.io.IOException {
            this.console.write(bytes, offset, length);
            this.captured.write(bytes, offset, length);
        }
    }
}
