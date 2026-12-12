package io.github.skyglass.ddc.gateway.bdd.statementintake.connectwiththejdbcdriver.jdbcdriver;

import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;

import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Properties;
import java.util.Set;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionException;
import java.util.concurrent.TimeUnit;

import org.springframework.context.ApplicationContext;

import io.cucumber.java.After;
import io.cucumber.java.en.Given;
import io.cucumber.java.en.Then;
import io.cucumber.java.en.When;
import io.github.skyglass.ddc.database.spi.LoginCredentials;
import io.github.skyglass.ddc.gateway.access.RecordingLog;
import io.github.skyglass.ddc.gateway.access.ScenarioLoginTimer;
import io.github.skyglass.ddc.gateway.access.StandInIdentityProvider;
import io.github.skyglass.ddc.gateway.access.application.service.TokenLoginAdmitterUseCase;
import io.github.skyglass.ddc.gateway.access.domain.PasswordLogins;
import io.github.skyglass.ddc.gateway.bdd.statementintake.RecordingProviders;
import io.github.skyglass.ddc.gateway.bdd.statementintake.StandInTokenLogins;
import io.github.skyglass.ddc.gateway.intake.application.port.DatabaseProviderLoader;
import io.github.skyglass.ddc.gateway.intake.application.service.ProtocolSessionKeeperUseCase;
import io.github.skyglass.ddc.gateway.intake.domain.ProtocolSessions;
import io.github.skyglass.ddc.gateway.intake.internal.adapter.websocket.OwnWebSocketInstance;
import io.github.skyglass.ddc.testsupport.TestCertificateAuthority;

/**
 * The glue of {@code jdbc-driver}: Rewind Bank's analyst and {@code bank-app} connect with {@code ddc-jdbc} to a
 * WebSocket instance of the scenario's own on the shared PostgreSQL, and the conformance corpus runs through
 * PostgreSQL's own driver directly and through {@code ddc-jdbc} on the gateway; the token logins go through a stand-in
 * realm and a stand-in of the provider, and the real Keycloak is {@code JavaClientWritesWithItsOwnLoginIT}'s.
 */
public class JdbcDriverUseCaseAcceptanceTest {
    private static final String REWIND_BANK = "rewind-bank";
    private static final Duration AT_ONCE = Duration.ofSeconds(10);

    private final ApplicationContext application;
    private final JdbcDriverDatabase database = new JdbcDriverDatabase();
    private final ScenarioLoginTimer timer = new ScenarioLoginTimer(Instant.parse("2026-12-11T12:00:00Z"));
    private final StandInIdentityProvider realm = new StandInIdentityProvider(this.timer::now);
    private final List<Connection> connections = new ArrayList<>();
    private boolean created;
    private RecordingProviders providers;
    private OwnWebSocketInstance instance;
    private String options = "";
    private Properties login;
    private String expectedRole;
    private String token;
    private String secret;
    private Connection connection;
    private List<String> schemas;
    private List<String> balances;
    private List<String> directTranscript;
    private List<String> gatewayTranscript;
    private Statement running;
    private CompletableFuture<Boolean> runningResult;
    private SQLException refusal;
    private ResultSet idle;
    private long idleRows;
    private OwnWebSocketInstance second;
    private StandInTraefik traefik;
    private Connection inTransaction;
    private CompletableFuture<Integer> insert;

    JdbcDriverUseCaseAcceptanceTest(final ApplicationContext application) {
        this.application = application;
    }

    @After(order = 1)
    public void closeEverything() throws Exception {
        for (final Connection open : this.connections) {
            open.close();
        }
        if (this.traefik != null) {
            this.traefik.close();
        }
        if (this.instance != null) {
            this.instance.close();
        }
        if (this.second != null) {
            this.second.close();
        }
        if (this.created) {
            this.database.drop();
        }
    }

    @Given("the analyst adds the driver to a JDBC tool with URL {string}")
    public void theAnalystAddsTheDriver(final String url) {
        assertThat(url).startsWith("jdbc:ddc://gateway/bank?");
        this.options = url.substring(url.indexOf('?') + 1);
        database();
    }

    // [at -> scn~statement-intake.jdbc-driver-connects-a-jdbc-tool-to-the-gateway~1]
    @When("the analyst logs in as {string} and reads {string}")
    public void theAnalystLogsInAndReads(final String analyst, final String table) throws SQLException {
        assertThat(analyst).isEqualTo("analyst");
        final Connection tool = connect(this.database.login(JdbcDriverDatabase.ANALYST));
        this.schemas = new ArrayList<>();
        try (ResultSet rows = tool.getMetaData().getSchemas()) {
            while (rows.next()) {
                this.schemas.add(rows.getString("TABLE_SCHEM"));
            }
        }
        this.balances = balances(tool, table);
    }

    @Then("the tool lists the schemas and returns the balances as from the database")
    public void theToolListsTheSchemasAndReturnsTheBalances() throws SQLException {
        assertThat(this.schemas).contains(JdbcDriverDatabase.SCHEMA, "public");
        try (Connection direct = this.database.directly(JdbcDriverDatabase.ANALYST)) {
            assertThat(this.balances).isEqualTo(balances(direct, "account_state")).hasSize(3);
        }
    }

    @Given("the URL has {string} and {string} has a token of the realm")
    public void theUrlHasAndAClientHasAToken(final String option, final String client) {
        this.options = option;
        standIns();
        this.token = this.realm.accessToken(client, Set.of(StandInIdentityProvider.DATABASE_SCOPE));
        this.expectedRole = JdbcDriverDatabase.BANK_APP;
        this.login = new Properties();
        this.login.setProperty("user", this.expectedRole);
        this.login.setProperty("accessToken", this.token);
    }

    @Given("the URL has {string} and {string} passes its client ID and secret as user and password")
    public void theUrlHasAndAClientPassesItsSecret(final String option, final String client) {
        this.options = option;
        standIns();
        this.secret = this.realm.secretOf(client);
        this.expectedRole = client;
        this.login = new Properties();
        this.login.setProperty("user", client);
        this.login.setProperty("password", this.secret);
    }

    // [at -> scn~statement-intake.jdbc-driver-logs-in-with-a-token-through-the-driver~1]
    // [at -> scn~statement-intake.jdbc-driver-logs-in-with-its-client-id-and-secret~1]
    @When("{string} connects")
    public void theClientConnects(final String client) throws SQLException {
        assertThat(client).isEqualTo("bank-app");
        this.connection = connect(this.login);
    }

    @Then("the driver sends the token and the session runs as the role the token maps to")
    public void theDriverSendsTheToken() {
        assertThat(this.providers.logins()).singleElement().isInstanceOfSatisfying(LoginCredentials.Token.class,
                opened -> {
                    assertThat(opened.user()).isEqualTo(this.expectedRole);
                    assertThat(opened.token().value()).isEqualTo(this.token);
                });
    }

    @Then("the gateway exchanges them for a token, the session runs as the role the token maps to, and no secret is logged")
    public void theGatewayExchangesThemForAToken() {
        assertThat(this.providers.logins()).singleElement().isInstanceOfSatisfying(LoginCredentials.Token.class,
                opened -> {
                    assertThat(opened.user()).isEqualTo(this.expectedRole);
                    assertThat(opened.token().value()).isNotEqualTo(this.secret);
                });
        assertThat(this.instance.operatorLog()).isNotEmpty().noneMatch(entry -> entry.contains(this.secret));
    }

    @Given("the conformance corpus of reads, writes, prepared statements, batches, large results, transactions, metadata, errors, and a second statement while a result is open")
    public void theConformanceCorpus() {
        database();
    }

    // [at -> scn~statement-intake.jdbc-driver-gives-the-same-answers-as-postgresqls-driver~1]
    @When("it runs through PostgreSQL's driver on PostgreSQL and through the driver on the gateway")
    public void itRunsThroughBothDrivers() throws SQLException {
        try (Connection direct = this.database.directly(JdbcDriverDatabase.BANK_APP)) {
            this.directTranscript = ConformanceCorpus.run(direct);
        }
        this.gatewayTranscript = ConformanceCorpus.run(connect(this.database.login(JdbcDriverDatabase.BANK_APP)));
    }

    @Then("both give the same rows, column types, update counts, SQLSTATEs, and metadata")
    public void bothGiveTheSameAnswers() {
        assertThat(this.directTranscript).hasSizeGreaterThan(60);
        assertThat(String.join("\n", this.gatewayTranscript)).isEqualTo(String.join("\n", this.directTranscript));
    }

    @Given("a URL with {string}, {string}, {string}, and {string}")
    public void aUrlWith(final String schema, final String application, final String readOnly, final String fetch) {
        assertThat(List.of(schema, application, readOnly, fetch)).containsExactly("currentSchema", "ApplicationName",
                "readOnly", "defaultRowFetchSize");
        database();
        this.options = "currentSchema=" + JdbcDriverDatabase.SCHEMA + "&ApplicationName=bank-app&readOnly=true"
                + "&defaultRowFetchSize=2";
    }

    // [at -> scn~statement-intake.jdbc-driver-keeps-the-options-of-postgresqls-driver~1]
    @When("{string} connects through the driver")
    public void theClientConnectsThroughTheDriver(final String client) throws SQLException {
        assertThat(client).isEqualTo("bank-app");
        this.connection = connect(this.database.login(JdbcDriverDatabase.BANK_APP));
    }

    @Then("each option behaves as in PostgreSQL's driver, and the database session shows {string} as its application name")
    public void eachOptionBehaves(final String application) throws SQLException {
        try (Statement statement = this.connection.createStatement()) {
            assertThat(statement.getFetchSize()).isEqualTo(2);
            try (ResultSet rows = statement.executeQuery("SELECT count(*) FROM account_state")) {
                rows.next();
                assertThat(rows.getLong(1)).isEqualTo(3);
            }
            try (ResultSet rows = statement.executeQuery("SELECT application_name FROM pg_stat_activity "
                    + "WHERE pid = pg_backend_pid()")) {
                rows.next();
                assertThat(rows.getString(1)).isEqualTo(application);
            }
            assertThat(this.connection.isReadOnly()).isTrue();
            this.connection.setAutoCommit(false);
            final SQLException refused = catchSqlException(() -> statement.executeUpdate(
                    "UPDATE account_state SET balance = 0"));
            assertThat(refused.getSQLState()).isEqualTo("25006");
            this.connection.rollback();
            this.connection.setAutoCommit(true);
        }
    }

    @Given("{string} runs {string} through the driver")
    public void theClientRuns(final String client, final String sql) throws SQLException {
        assertThat(client).isEqualTo("bank-app");
        database();
        this.connection = connect(this.database.login(JdbcDriverDatabase.BANK_APP));
        this.running = this.connection.createStatement();
        this.runningResult = CompletableFuture.supplyAsync(() -> {
            try {
                return this.running.execute(sql);
            } catch (final SQLException exception) {
                throw new CompletionException(exception);
            }
        });
        await().atMost(AT_ONCE).until(() -> this.database.countAsDba("SELECT count(*) FROM pg_stat_activity WHERE "
                + "usename = '" + JdbcDriverDatabase.BANK_APP + "' AND state = 'active' AND query = '" + sql + "'")
                == 1);
    }

    // [at -> scn~statement-intake.jdbc-driver-cancels-a-running-statement-from-another-thread~1]
    @When("another thread cancels the statement")
    public void anotherThreadCancels() throws Exception {
        CompletableFuture.runAsync(() -> {
            try {
                this.running.cancel();
            } catch (final SQLException exception) {
                throw new CompletionException(exception);
            }
        }).get(AT_ONCE.toSeconds(), TimeUnit.SECONDS);
    }

    @Then("the statement ends with SQLSTATE {string} and the connection runs the next statement")
    public void theStatementEndsWith(final String sqlState) throws Exception {
        final Throwable failure = org.assertj.core.api.Assertions.catchThrowable(() -> this.runningResult.get(
                AT_ONCE.toSeconds(), TimeUnit.SECONDS));
        assertThat(failure).hasCauseInstanceOf(SQLException.class);
        assertThat(((SQLException) failure.getCause()).getSQLState()).isEqualTo(sqlState);
        try (Statement next = this.connection.createStatement(); ResultSet rows = next.executeQuery("SELECT 1")) {
            assertThat(rows.next()).isTrue();
            assertThat(rows.getInt(1)).isEqualTo(1);
        }
    }

    @Given("the role of {string} may read {string} but not write it")
    public void theRoleMayReadButNotWrite(final String analyst, final String table) {
        assertThat(List.of(analyst, table)).containsExactly("analyst", "account_state");
        database();
    }

    // [at -> scn~statement-intake.jdbc-driver-lets-the-database-refuse-a-role-without-the-grant~1]
    @When("the analyst inserts into {string} through the driver")
    public void theAnalystInserts(final String table) throws SQLException {
        final Connection analyst = connect(this.database.login(JdbcDriverDatabase.ANALYST));
        try (Statement statement = analyst.createStatement()) {
            this.refusal = catchSqlException(() -> statement.executeUpdate("INSERT INTO " + JdbcDriverDatabase.SCHEMA
                    + "." + table + " VALUES ('A-9', 'Mallory', 1000000, DATE '2026-12-11', false)"));
        }
    }

    @Then("PostgreSQL refuses it with SQLSTATE {string}, passed through unchanged, and no row is written")
    public void postgresqlRefusesIt(final String sqlState) {
        assertThat(this.refusal.getSQLState()).isEqualTo(sqlState);
        assertThat(this.refusal.getMessage()).startsWith("ERROR: permission denied for table account_state");
        assertThat(this.database.countAsDba("SELECT count(*) FROM " + JdbcDriverDatabase.TABLE)).isEqualTo(3);
    }

    @Given("{string} reads the first rows of a result of 5000 rows in autocommit through the driver")
    public void theClientReadsTheFirstRowsOfAResult(final String client) throws SQLException {
        readTheFirstRows(client, "SELECT g FROM generate_series(1, 5000) g");
    }

    @Given("{string} reads the first rows of a result larger than the idle cursor's limit of bytes through the driver")
    public void theClientReadsTheFirstRowsOfALargeResult(final String client) throws SQLException {
        readTheFirstRows(client, "SELECT g, repeat('x', 1000) FROM generate_series(1, 20000) g");
    }

    private void readTheFirstRows(final String client, final String sql) throws SQLException {
        assertThat(client).isEqualTo("bank-app");
        database();
        this.connection = connect(this.database.login(JdbcDriverDatabase.BANK_APP));
        final Statement statement = this.connection.createStatement();
        statement.setFetchSize(100);
        this.idle = statement.executeQuery(sql);
        for (int row = 0; row < 10; row++) {
            assertThat(this.idle.next()).isTrue();
            this.idleRows++;
        }
        assertThat(sessionState()).isEqualTo("idle in transaction");
    }

    // [at -> scn~statement-intake.jdbc-driver-releases-a-result-the-client-stopped-reading~1]
    // [at -> scn~statement-intake.jdbc-driver-closes-a-large-result-the-client-stopped-reading~1]
    @When("it reads nothing for longer than the idle cursor timeout")
    public void itReadsNothingForLongerThanTheIdleCursorTimeout() {
        this.instance.releaseIdleResults(Instant.now().plusSeconds(31));
        await().atMost(AT_ONCE).until(() -> "idle".equals(sessionState()));
    }

    @Then("its database session no longer waits in a transaction, and the rest of the rows still come")
    public void theRestOfTheRowsStillCome() throws SQLException {
        while (this.idle.next()) {
            this.idleRows++;
        }
        assertThat(this.idleRows).isEqualTo(5000);
        assertThat(sessionState()).isEqualTo("idle");
    }

    @Then("its database session no longer waits in a transaction, and the next fetch beyond the rows the driver already "
            + "holds is refused with SQLSTATE {string}")
    public void theNextFetchIsRefused(final String sqlState) {
        final SQLException refused = catchSqlException(() -> {
            while (this.idle.next()) {
                this.idleRows++;
            }
        });
        assertThat(this.idleRows).as("the first chunk and the chunks of the fetches on their way").isIn(100L, 200L, 300L);
        assertThat(refused.getSQLState()).isEqualTo(sqlState);
        assertThat(refused.getMessage()).startsWith("E-SPI-6").contains("ddc.gateway.ws.idle-cursor-max-bytes");
        assertThat(sessionState()).isEqualTo("idle");
    }

    @Given("{string} is connected through {string} with URL {string}")
    public void theClientIsConnectedThrough(final String client, final String first, final String url)
            throws SQLException {
        assertThat(client).isEqualTo("bank-app");
        assertThat(first).isEqualTo("gw-1");
        assertThat(url).startsWith("jdbc:ddc://gw-1,gw-2/bank?");
        database();
        instance();
        this.second = newInstance();
        this.connection = connect("localhost:" + instance().port() + ",localhost:" + this.second.port(),
                this.database.login(JdbcDriverDatabase.BANK_APP));
        assertThat(balances(this.connection, "account_state")).hasSize(3);
        this.inTransaction = connect("localhost:" + instance().port() + ",localhost:" + this.second.port(),
                this.database.login(JdbcDriverDatabase.BANK_APP));
        this.inTransaction.setAutoCommit(false);
        try (Statement statement = this.inTransaction.createStatement()) {
            statement.executeUpdate("UPDATE " + JdbcDriverDatabase.TABLE + " SET balance = balance - 10"
                    + " WHERE account_id = 'A-1'");
        }
    }

    // [at -> scn~statement-intake.jdbc-driver-fails-over-to-another-gateway-instance~1]
    @When("{string} stops between two statements")
    public void theInstanceStops(final String first) {
        assertThat(first).isEqualTo("gw-1");
        this.instance.close();
        noticed(this.connection);
        noticed(this.inTransaction);
    }

    @Then("the next statement runs through {string} without an error to {string}")
    public void theNextStatementRunsThrough(final String next, final String client) throws SQLException {
        assertThat(next).isEqualTo("gw-2");
        assertThat(client).isEqualTo("bank-app");
        assertThat(balances(this.connection, "account_state")).hasSize(3);
    }

    @Then("a transaction in progress when {string} stopped is reported as failed with SQLSTATE {string} and a mitigation to retry it")
    public void aTransactionInProgressIsReportedAsFailed(final String first, final String sqlState)
            throws SQLException {
        assertThat(first).isEqualTo("gw-1");
        final SQLException failed = catchSqlException(() -> balances(this.inTransaction, "account_state"));
        assertThat(failed.getSQLState()).isEqualTo(sqlState);
        assertThat(failed.getMessage()).startsWith("E-JDBC-30").contains("Run the transaction again");
        this.inTransaction.rollback();
        assertThat(balances(this.inTransaction, "account_state")).contains("A-1=250.00");
    }

    @Given("{string} is connected with URL {string}, one address in front of the instances")
    public void theClientIsConnectedBehindOneAddress(final String client, final String url) throws SQLException {
        assertThat(client).isEqualTo("bank-app");
        assertThat(url).startsWith("jdbc:ddc://gateway/bank?");
        database();
        instance();
        this.second = newInstance();
        this.traefik = new StandInTraefik(instance().port());
        this.connection = connect("localhost:" + this.traefik.port(), this.database.login(JdbcDriverDatabase.BANK_APP));
        assertThat(balances(this.connection, "account_state")).hasSize(3);
    }

    // [at -> scn~statement-intake.jdbc-driver-reconnects-to-the-same-address-when-an-instance-drains~1]
    @When("its instance drains between two statements")
    public void itsInstanceDrains() {
        this.traefik.sendTo(this.second.port());
        this.instance.drain().orTimeout(AT_ONCE.toSeconds(), TimeUnit.SECONDS).join();
        noticed(this.connection);
    }

    @Then("the driver connects to {string} again, and the next statement runs without an error to {string}")
    public void theDriverConnectsAgain(final String address, final String client) throws SQLException {
        assertThat(address).isEqualTo("gateway");
        assertThat(client).isEqualTo("bank-app");
        assertThat(balances(this.connection, "account_state")).hasSize(3);
        assertThat(this.providers.logins()).hasSize(2);
    }

    @Given("{string} has sent an insert of a transfer in autocommit through the driver")
    public void theClientHasSentAnInsert(final String client) throws SQLException {
        assertThat(client).isEqualTo("bank-app");
        database();
        this.traefik = new StandInTraefik(instance().port());
        this.connection = connect("localhost:" + this.traefik.port(), this.database.login(JdbcDriverDatabase.BANK_APP));
        final Statement statement = this.connection.createStatement();
        this.insert = CompletableFuture.supplyAsync(() -> {
            try {
                return statement.executeUpdate("INSERT INTO " + JdbcDriverDatabase.TABLE + " SELECT 'T-1', 'Anna',"
                        + " 10.00, DATE '2026-12-11', false FROM pg_sleep(2)");
            } catch (final SQLException exception) {
                throw new CompletionException(exception);
            }
        });
        await().atMost(AT_ONCE).until(() -> this.database.countAsDba("SELECT count(*) FROM pg_stat_activity"
                + " WHERE usename = '" + JdbcDriverDatabase.BANK_APP + "' AND query LIKE 'INSERT%'") == 1);
    }

    // [at -> scn~statement-intake.jdbc-driver-never-sends-a-statement-again-after-its-connection-dropped~1]
    @When("the connection drops before the answer arrives")
    public void theConnectionDrops() {
        this.traefik.dropAll();
    }

    @Then("the insert fails with SQLSTATE {string} and a mitigation to check whether the transfer was booked before retrying")
    public void theInsertFails(final String sqlState) {
        final SQLException failed = catchSqlException(() -> {
            try {
                this.insert.join();
            } catch (final CompletionException exception) {
                throw (SQLException) exception.getCause();
            }
        });
        assertThat(failed.getSQLState()).isEqualTo(sqlState);
        assertThat(failed.getMessage()).startsWith("E-JDBC-29").contains("Check whether the statement took effect");
    }

    @Then("the driver has not sent the insert again, and the next statement runs on a new connection")
    public void theDriverHasNotSentTheInsertAgain() throws SQLException {
        assertThat(this.providers.logins()).hasSize(1);
        assertThat(balances(this.connection, "account_state")).hasSizeBetween(3, 4);
        assertThat(this.providers.logins()).hasSize(2);
        await().atMost(AT_ONCE).until(() -> this.database.countAsDba("SELECT count(*) FROM pg_stat_activity"
                + " WHERE usename = '" + JdbcDriverDatabase.BANK_APP + "' AND query LIKE 'INSERT%'") == 0);
        assertThat(this.database.countAsDba("SELECT count(*) FROM " + JdbcDriverDatabase.TABLE
                + " WHERE account_id = 'T-1'")).isLessThanOrEqualTo(1);
    }

    @Given("{string} logs in with a token supplier, and its first token expires in 5 seconds")
    public void theClientLogsInWithATokenSupplier(final String client) throws SQLException {
        tokenLogin(client);
        this.login.put("ddc.tokenSupplier", (java.util.function.Supplier<String>) () -> this.realm.accessToken(client,
                Set.of(StandInIdentityProvider.DATABASE_SCOPE)));
        this.connection = connect(this.login);
    }

    @Given("{string} logs in with a fixed access token that expires in 5 seconds")
    public void theClientLogsInWithAFixedToken(final String client) throws SQLException {
        tokenLogin(client);
        this.login.setProperty("accessToken", this.realm.accessToken(client,
                Set.of(StandInIdentityProvider.DATABASE_SCOPE)));
        this.connection = connect(this.login);
    }

    // [at -> scn~statement-intake.jdbc-driver-reconnects-with-a-fresh-token-from-its-supplier~1]
    // [at -> scn~statement-intake.jdbc-driver-reports-that-a-fixed-token-expired~1]
    @When("the gateway ends the session because the token expired")
    public void theGatewayEndsTheSession() {
        this.timer.pass(Duration.ofSeconds(6));
        await().atMost(AT_ONCE).until(() -> this.providers.closed() == 1);
        noticed(this.connection);
    }

    /** Waits until the driver saw its connection end, so that the next statement comes after the drop. */
    private static void noticed(final Connection connection) {
        await().atMost(AT_ONCE).until(() -> !connection.isValid(1));
    }

    @Then("the next statement runs on a new session with a fresh token from the supplier, without an error to {string}")
    public void theNextStatementRunsWithAFreshToken(final String client) throws SQLException {
        assertThat(client).isEqualTo("bank-app");
        try (Statement statement = this.connection.createStatement()) {
            statement.executeUpdate("SET application_name = 'bank-app'");
        }
        assertThat(this.providers.logins()).hasSize(2).extracting(opened -> ((LoginCredentials.Token) opened)
                .token().value()).doesNotHaveDuplicates();
    }

    @Then("the next statement fails with an error code whose mitigation names a token supplier or a client-secret login")
    public void theNextStatementFailsWithATokenMitigation() throws SQLException {
        try (Statement statement = this.connection.createStatement()) {
            final SQLException failed = catchSqlException(() -> statement.executeUpdate(
                    "SET application_name = 'bank-app'"));
            assertThat(failed.getSQLState()).isEqualTo("28000");
            assertThat(failed.getMessage()).startsWith("E-JDBC-31").contains("ddc.tokenSupplier", "login=client-secret");
        }
    }

    private void tokenLogin(final String client) {
        assertThat(client).isEqualTo("bank-app");
        this.options = "login=token";
        standIns();
        this.realm.issueTokensFor(Duration.ofSeconds(5));
        this.login = new Properties();
        this.login.setProperty("user", JdbcDriverDatabase.BANK_APP);
    }

    private String sessionState() {
        return this.database.textAsDba("SELECT state FROM pg_stat_activity WHERE usename = '"
                + JdbcDriverDatabase.BANK_APP + "'");
    }

    private void database() {
        if (!this.created) {
            this.database.create();
            this.created = true;
        }
    }

    private void standIns() {
        instance();
        this.providers.standIn();
    }

    private Connection connect(final Properties properties) throws SQLException {
        return connect("localhost:" + instance().port(), properties);
    }

    private Connection connect(final String hosts, final Properties properties) throws SQLException {
        final String url = "jdbc:ddc://" + hosts + "/" + REWIND_BANK + "?sslrootcert="
                + TestCertificateAuthority.shared().caCertificate() + (this.options.isEmpty() ? "" : "&"
                        + this.options);
        final Connection opened = DriverManager.getConnection(url, properties);
        this.connections.add(opened);
        return opened;
    }

    private OwnWebSocketInstance instance() {
        if (this.instance == null) {
            this.providers = new RecordingProviders(this.application.getBean(DatabaseProviderLoader.class));
            this.instance = newInstance();
        }
        return this.instance;
    }

    private OwnWebSocketInstance newInstance() {
        return new OwnWebSocketInstance(this.application, new ProtocolSessionKeeperUseCase(
                new ProtocolSessions(10, Duration.ofSeconds(20)), Clock.systemUTC()),
                new OwnWebSocketInstance.Options(Set.of(), 1_048_576, new StandInTokenLogins(
                        new TokenLoginAdmitterUseCase(this.realm, this.realm, PasswordLogins.POSTGRESQL,
                                this.timer, new RecordingLog(new ArrayList<>()))), this.providers));
    }

    private static List<String> balances(final Connection connection, final String table) throws SQLException {
        final List<String> balances = new ArrayList<>();
        try (Statement statement = connection.createStatement(); ResultSet rows = statement.executeQuery(
                "SELECT account_id, balance FROM " + JdbcDriverDatabase.SCHEMA + "." + table + " ORDER BY 1")) {
            while (rows.next()) {
                balances.add(rows.getString(1) + "=" + rows.getBigDecimal(2));
            }
        }
        return balances;
    }

    private static SQLException catchSqlException(final Failing call) {
        try {
            call.run();
        } catch (final SQLException exception) {
            return exception;
        }
        throw new AssertionError("The database did not refuse the statement.");
    }

    @FunctionalInterface
    private interface Failing {
        void run() throws SQLException;
    }
}
