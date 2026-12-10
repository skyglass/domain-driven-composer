package io.github.skyglass.ddc.gateway.bdd.statementintake.serveadatabaseneutralprotocol.neutralprotocolsessionserver;

import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;

import java.sql.Connection;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.CompletableFuture;

import org.springframework.context.ApplicationContext;

import io.cucumber.java.After;
import io.cucumber.java.en.Given;
import io.cucumber.java.en.Then;
import io.cucumber.java.en.When;
import io.github.skyglass.ddc.database.spi.LoginCredentials;
import io.github.skyglass.ddc.database.spi.TokenLogins;
import io.github.skyglass.ddc.gateway.access.RecordingLog;
import io.github.skyglass.ddc.gateway.access.ScenarioLoginTimer;
import io.github.skyglass.ddc.gateway.access.StandInIdentityProvider;
import io.github.skyglass.ddc.gateway.access.application.service.TokenLoginAdmitterUseCase;
import io.github.skyglass.ddc.gateway.access.domain.PasswordLogins;
import io.github.skyglass.ddc.gateway.bdd.statementintake.TellerDatabase;
import io.github.skyglass.ddc.gateway.bdd.statementintake.TellerSteps;
import io.github.skyglass.ddc.gateway.intake.application.port.DatabaseProviderLoader;
import io.github.skyglass.ddc.gateway.intake.application.service.NeutralProtocolSessionServerUseCase;
import io.github.skyglass.ddc.gateway.intake.application.service.ProtocolSessionKeeperUseCase;
import io.github.skyglass.ddc.gateway.intake.domain.ProtocolSessions;
import io.github.skyglass.ddc.gateway.intake.internal.adapter.protocol.OwnProtocolInstance;
import io.github.skyglass.ddc.gateway.intake.internal.adapter.websocket.NeutralProtocolClient;
import io.github.skyglass.ddc.gateway.intake.internal.adapter.websocket.OwnWebSocketInstance;
import tools.jackson.databind.JsonNode;

/**
 * The glue of {@code neutral-protocol-session-server}: Rewind Bank's tellers and its {@code bank-app} client log in
 * through a WebSocket instance of the scenario's own, with its session limit, allowed origins, and message size, on the
 * shared PostgreSQL; the token logins go through a stand-in realm and a stand-in of the provider.
 */
public class NeutralProtocolSessionServerUseCaseAcceptanceTest {
    private static final String REWIND_BANK = "rewind-bank";
    private static final String TELLER = "teller";
    private static final String IDLE = "idle";
    private static final String OTHER = "other";
    private static final Duration AT_ONCE = Duration.ofSeconds(3);

    private final ApplicationContext application;
    private final TellerDatabase teller;
    private final ScenarioLoginTimer timer = new ScenarioLoginTimer(Instant.parse("2026-12-10T12:00:00Z"));
    private final StandInIdentityProvider realm = new StandInIdentityProvider(this.timer::now);
    private final Map<String, NeutralProtocolClient> clients = new HashMap<>();
    private final Map<String, NeutralProtocolClient.Handshake> handshakes = new LinkedHashMap<>();
    private final List<JsonNode> chunks = new ArrayList<>();
    private final Set<String> allowedOrigins = new LinkedHashSet<>();
    private final List<Connection> databaseSessions = new ArrayList<>();
    private int sessionLimit = 10;
    private long maxMessageSize = 1_048_576;
    private ProtocolSessionKeeperUseCase keeper;
    private RecordingProviders providers;
    private OwnWebSocketInstance instance;
    private OwnProtocolInstance databaseProtocol;
    private JsonNode login;
    private JsonNode answer;
    private JsonNode batch;
    private final List<JsonNode> preparedRuns = new ArrayList<>();
    private String token;
    private String secret;
    private long cancelledAfter;
    private CompletableFuture<Void> drained;
    private JsonNode commit;

    NeutralProtocolSessionServerUseCaseAcceptanceTest(final ApplicationContext application, final TellerSteps teller) {
        this.application = application;
        this.teller = teller.teller();
    }

    @After(order = 1)
    public void closeTheInstance() throws Exception {
        this.clients.values().forEach(NeutralProtocolClient::close);
        for (final Connection session : this.databaseSessions) {
            session.close();
        }
        if (this.databaseProtocol != null) {
            this.databaseProtocol.close();
        }
        if (this.instance != null) {
            this.instance.close();
        }
    }

    @Given("the DBA created the schemas {string} and {string} with the teller's grants")
    public void theDbaCreatedTheSchemas(final String accounts, final String transfers) {
        assertThat(List.of(accounts, transfers)).containsExactly("accounts", "transfers");
        this.teller.createSchemas();
    }

    @Given("the account {int} holds {int}")
    public void theAccountHolds(final int account, final int balance) throws SQLException {
        try (Connection direct = this.teller.directly(); Statement statement = direct.createStatement()) {
            statement.execute("INSERT INTO accounts.account (id, balance) VALUES (" + account + ", " + balance + ")");
        }
    }

    @Given("the installation allows the browser origin {string}")
    public void theInstallationAllows(final String origin) {
        this.allowedOrigins.add(origin);
    }

    @Given("the installation limits a message to {int} bytes")
    public void theInstallationLimitsAMessage(final int bytes) {
        this.maxMessageSize = bytes;
    }

    @Given("the instance takes at most {int} sessions of both protocols together")
    public void theInstanceTakesAtMost(final int limit) {
        this.sessionLimit = limit;
    }

    @Given("a teller is logged in through the WebSocket protocol")
    public void aTellerIsLoggedIn() {
        assertThat(logInAsTeller(TELLER, 1).path("status").asString()).isEqualTo("ok");
    }

    @Given("a teller is logged in through the WebSocket protocol and runs no statement")
    public void anIdleTellerIsLoggedIn() {
        assertThat(logInAsTeller(IDLE, 1).path("status").asString()).isEqualTo("ok");
    }

    @Given("another teller is logged in through the WebSocket protocol and has begun a transaction")
    public void anotherTellerHasBegunATransaction() {
        assertThat(logInAsTeller(OTHER, 1).path("status").asString()).isEqualTo("ok");
        ok(client(OTHER).request(Map.of("command", "setAttributes", "attributes", Map.of("autocommit", false))));
        ok(client(OTHER).request(execute("INSERT INTO accounts.account (id) VALUES (30)")));
    }

    @Given("a teller is logged in through the database's own protocol")
    public void aTellerIsLoggedInThroughTheDatabasesProtocol() throws SQLException {
        this.databaseProtocol = new OwnProtocolInstance(this.application, keeper());
        this.databaseSessions.add(this.teller.throughPort(this.databaseProtocol.port(), REWIND_BANK));
    }

    @Given("client {string} logged in through the WebSocket protocol as {string} with an access token that expires in {int} seconds")
    public void clientLoggedInWithAShortToken(final String client, final String role, final int seconds) {
        this.realm.issueTokensFor(Duration.ofSeconds(seconds));
        logInWithToken(client, role);
        assertThat(this.login.path("status").asString()).isEqualTo("ok");
    }

    // [at -> scn~statement-intake.neutral-protocol-session-server-logs-in-with-a-database-password~1]
    @When("a teller logs in through the WebSocket protocol with the teller's database password, as client {string} {word} with driver {string}")
    public void aTellerLogsInAsAClient(final String clientName, final String clientVersion, final String driver) {
        final Map<String, Object> message = tellerLogin(1);
        message.put("clientName", clientName);
        message.put("clientVersion", clientVersion);
        message.put("driverName", driver);
        this.login = connect(TELLER).request(message);
    }

    @When("the teller executes {string}")
    public void theTellerExecutes(final String sql) {
        this.answer = client(TELLER).request(execute(sql));
    }

    // [at -> scn~statement-intake.neutral-protocol-session-server-forwards-an-access-token~1]
    // [at -> scn~statement-intake.neutral-protocol-session-server-refuses-an-invalid-token~1]
    // [at -> scn~statement-intake.neutral-protocol-session-server-ends-a-session-when-its-token-expires~1]
    @When("client {string} logs in through the WebSocket protocol as {string} with its access token")
    public void clientLogsInWithItsToken(final String client, final String role) {
        logInWithToken(client, role);
    }

    // [at -> scn~statement-intake.neutral-protocol-session-server-exchanges-a-client-secret~1]
    @When("client {string} logs in through the WebSocket protocol with its client ID and secret")
    public void clientLogsInWithItsSecret(final String client) {
        startWithStandIns();
        this.secret = this.realm.secretOf(client);
        this.login = connect(TELLER).request(Map.of("command", "login", "protocolVersion", 1, "database",
                REWIND_BANK, "clientId", client, "clientSecret", this.secret));
    }

    @When("client {string} logs in through the WebSocket protocol as {string} with an expired access token")
    public void clientLogsInWithAnExpiredToken(final String client, final String role) {
        this.realm.issueTokensFor(Duration.ofMinutes(1));
        startWithStandIns();
        this.token = this.realm.accessToken(client, Set.of(StandInIdentityProvider.DATABASE_SCOPE));
        this.timer.pass(Duration.ofMinutes(2));
        this.login = connect(TELLER).request(tokenLogin(role));
    }

    // [at -> scn~statement-intake.neutral-protocol-session-server-refuses-an-unknown-protocol-version~1]
    @When("a teller logs in through the WebSocket protocol with protocol version {int}")
    public void aTellerLogsInWithVersion(final int version) {
        this.login = logInAsTeller(TELLER, version);
    }

    // [at -> scn~statement-intake.neutral-protocol-session-server-refuses-a-browser-origin~1]
    @When("a web page of {string} opens the WebSocket protocol")
    public void aWebPageOpensTheProtocol(final String origin) {
        this.handshakes.put(origin, NeutralProtocolClient.handshake(instance().port(), origin));
    }

    // [at -> scn~statement-intake.neutral-protocol-session-server-refuses-a-statement-before-the-login~1]
    @When("a client opens the WebSocket protocol and executes {string} without logging in")
    public void aClientExecutesWithoutLoggingIn(final String sql) {
        this.answer = connect(TELLER).request(execute(sql));
    }

    // [at -> scn~statement-intake.neutral-protocol-session-server-ends-a-session-on-an-oversized-message~1]
    @When("the teller sends a message of {int} bytes")
    public void theTellerSendsAMessageOf(final int bytes) {
        final String prefix = "{\"command\":\"execute\",\"sqlText\":\"SELECT '";
        final String suffix = "'\"}";
        client(TELLER).send(prefix + "x".repeat(bytes - prefix.length() - suffix.length()) + suffix);
    }

    // [at -> scn~statement-intake.neutral-protocol-session-server-fetches-a-large-result-in-chunks~1]
    @When("the teller executes {string} with a first chunk of {int} rows")
    public void theTellerExecutesWithAFirstChunk(final String sql, final int rows) {
        final Map<String, Object> message = execute(sql);
        message.put("fetchSize", rows);
        this.answer = ok(client(TELLER).request(message));
        this.chunks.add(this.answer.path("responseData").path("resultSet"));
    }

    @When("the teller fetches the rest of the result in chunks of {int} rows")
    public void theTellerFetchesTheRest(final int rows) {
        final int handle = this.chunks.getFirst().path("resultSetHandle").asInt();
        JsonNode chunk = this.chunks.getFirst();
        while (chunk.path("hasMore").booleanValue()) {
            chunk = ok(client(TELLER).request(Map.of("command", "fetch", "resultSetHandle", handle, "numRows",
                    rows))).path("responseData").path("resultSet");
            this.chunks.add(chunk);
        }
    }

    // [at -> scn~statement-intake.neutral-protocol-session-server-runs-batches-and-prepared-statements~1]
    @When("the teller executes the batch {string} and {string}")
    public void theTellerExecutesTheBatch(final String first, final String second) {
        this.batch = ok(client(TELLER).request(Map.of("command", "executeBatch", "sqlTexts", List.of(first,
                second))));
    }

    @When("the teller prepares {string} and executes it with {int} and {int}, then with {int} and {int}")
    public void theTellerPreparesAndExecutes(final String sql, final int firstBalance, final int firstId,
            final int secondBalance, final int secondId) {
        final int handle = ok(client(TELLER).request(Map.of("command", "createPreparedStatement", "sqlText", sql)))
                .path("responseData").path("statementHandle").asInt();
        this.preparedRuns.add(ok(client(TELLER).request(Map.of("command", "executePreparedStatement",
                "statementHandle", handle, "parameters", List.of(List.of(firstBalance, firstId))))));
        this.preparedRuns.add(ok(client(TELLER).request(Map.of("command", "executePreparedStatement",
                "statementHandle", handle, "parameters", List.of(List.of(secondBalance, secondId))))));
    }

    // [at -> scn~statement-intake.neutral-protocol-session-server-runs-a-transaction-by-its-attributes~1]
    @When("the teller sets the attributes autocommit false and current schema {string}")
    public void theTellerSetsTheAttributes(final String schema) {
        ok(client(TELLER).request(Map.of("command", "setAttributes", "attributes", Map.of("autocommit", false,
                "currentSchema", schema))));
    }

    @When("the teller executes {string} and rolls back")
    public void theTellerExecutesAndRollsBack(final String sql) {
        ok(client(TELLER).request(execute(sql)));
        ok(client(TELLER).request(Map.of("command", "rollback")));
    }

    @When("the teller executes {string} and commits")
    public void theTellerExecutesAndCommits(final String sql) {
        ok(client(TELLER).request(execute(sql)));
        ok(client(TELLER).request(Map.of("command", "commit")));
    }

    // [at -> scn~statement-intake.neutral-protocol-session-server-answers-metadata~1]
    @When("the teller asks for the tables of the schema {string}")
    public void theTellerAsksForTheTables(final String schema) {
        this.answer = ok(client(TELLER).request(Map.of("command", "getMetadata", "metadataType", "tables",
                "schemaPattern", schema)));
    }

    // [at -> scn~statement-intake.neutral-protocol-session-server-cancels-a-running-statement~1]
    @When("the teller executes {string} and cancels it a moment later")
    public void theTellerExecutesAndCancels(final String sql) {
        final long started = System.nanoTime();
        client(TELLER).send("{\"command\":\"execute\",\"sqlText\":\"" + sql + "\"}");
        await().pollDelay(Duration.ofMillis(500)).until(() -> true);
        client(TELLER).send("{\"command\":\"cancel\"}");
        this.answer = client(TELLER).next(Duration.ofSeconds(10));
        this.cancelledAfter = Duration.ofNanos(System.nanoTime() - started).toSeconds();
    }

    // [at -> scn~statement-intake.neutral-protocol-session-server-closes-a-dropped-session~1]
    @When("the teller's connection drops without a disconnect")
    public void theTellersConnectionDrops() {
        client(TELLER).abort();
    }

    @When("the access token expires")
    public void theAccessTokenExpires() {
        this.timer.pass(Duration.ofSeconds(61));
    }

    // [at -> scn~statement-intake.neutral-protocol-session-server-shares-the-session-limit~1]
    @When("another teller logs in through the WebSocket protocol")
    public void anotherTellerLogsIn() {
        this.login = logInAsTeller(OTHER, 1);
    }

    // [at -> scn~statement-intake.neutral-protocol-session-server-drains-its-sessions~1]
    @When("the instance drains")
    public void theInstanceDrains() {
        this.drained = instance().drain();
    }

    @When("the other teller commits the transaction")
    public void theOtherTellerCommits() {
        this.commit = client(OTHER).request(Map.of("command", "commit"));
    }

    @Then("the login answers with protocol version {int} and the provider {string}")
    public void theLoginAnswers(final int version, final String provider) {
        final JsonNode data = ok(this.login).path("responseData");
        assertThat(data.path("protocolVersion").asInt()).isEqualTo(version);
        assertThat(data.path("provider").asString()).isEqualTo(provider);
        assertThat(data.path("sessionId").asString()).isNotBlank();
    }

    @Then("the result has the column {string} of type {string} and the row {int}")
    public void theResultHas(final String column, final String type, final int value) {
        final JsonNode resultSet = ok(this.answer).path("responseData").path("resultSet");
        assertThat(resultSet.path("columns").path(0).path("name").asString()).isEqualTo(column);
        assertThat(resultSet.path("columns").path(0).path("type").asString()).isEqualTo(type);
        assertThat(resultSet.path("rows").path(0).path(0).decimalValue()).isEqualByComparingTo(
                java.math.BigDecimal.valueOf(value));
        assertThat(resultSet.path("hasMore").booleanValue()).isFalse();
    }

    @Then("the gateway's log names the client {string} {word} and the driver {string} of the session")
    public void theLogNamesTheClient(final String clientName, final String clientVersion, final String driver) {
        assertThat(this.instance.operatorLog()).anySatisfy(entry -> assertThat(entry).contains("role teller")
                .contains("client " + clientName + " " + clientVersion).contains("driver " + driver));
    }

    @Then("the provider opens a session of role {string} with that access token")
    public void theProviderOpensASessionWithThatToken(final String role) {
        ok(this.login);
        assertThat(this.providers.logins()).singleElement().isInstanceOfSatisfying(LoginCredentials.Token.class,
                opened -> {
                    assertThat(opened.user()).isEqualTo(role);
                    assertThat(opened.token().value()).isEqualTo(this.token);
                });
    }

    @Then("the provider opens a session of role {string} with the token the realm issued for that secret, never with the secret")
    public void theProviderOpensASessionWithTheIssuedToken(final String role) {
        ok(this.login);
        assertThat(this.providers.logins()).singleElement().isInstanceOfSatisfying(LoginCredentials.Token.class,
                opened -> {
                    assertThat(opened.user()).isEqualTo(role);
                    assertThat(opened.token().value()).isNotEqualTo(this.secret);
                    assertThat(this.realm.claims(opened.token().value()).subject()).isEqualTo(
                            this.realm.subjectOf(role));
                });
    }

    @Then("the login is refused with an error code {string} whose mitigation asks for a fresh access token")
    public void theLoginIsRefusedWithAFreshTokenMitigation(final String code) {
        assertThat(errorText(this.login)).startsWith(code + ":").contains("fresh access token");
    }

    @Then("the provider opened no session")
    public void theProviderOpenedNoSession() {
        assertThat(this.providers.logins()).isEmpty();
        assertThat(this.keeper.openSessions()).isZero();
    }

    @Then("the login is refused with an error code whose mitigation names the protocol versions the gateway serves")
    public void theLoginIsRefusedForItsVersion() {
        assertThat(errorText(this.login)).startsWith("E-GW-51:").contains("protocol versions 1");
    }

    @Then("the handshake from {string} is refused with HTTP status {int} and an error code whose mitigation names the allowed origins")
    public void theHandshakeIsRefused(final String origin, final int status) {
        final NeutralProtocolClient.Handshake handshake = this.handshakes.get(origin);
        assertThat(handshake.status()).isEqualTo(status);
        assertThat(handshake.body()).contains("E-GW-50").contains("ddc.gateway.ws.allowed-origins")
                .contains(this.allowedOrigins.iterator().next());
    }

    @Then("the handshake from {string} is accepted")
    public void theHandshakeIsAccepted(final String origin) {
        assertThat(this.handshakes.get(origin).status()).isEqualTo(101);
    }

    @Then("the answer is an error code whose mitigation says to log in first, and the gateway closes the connection")
    public void theAnswerSaysToLogInFirst() {
        assertThat(errorText(this.answer)).startsWith("E-GW-52:").contains("login first");
        assertThat(client(TELLER).closed(AT_ONCE).status()).isEqualTo(1008);
    }

    @Then("the gateway closes the connection with the status {string} and an error code")
    public void theGatewayClosesTheConnectionWith(final String status) {
        assertThat(status).isEqualTo("message too large");
        final NeutralProtocolClient.Closed closed = client(TELLER).closed(AT_ONCE);
        assertThat(closed.status()).isEqualTo(1009);
        assertThat(closed.reason()).startsWith("E-GW-53");
    }

    @Then("the provider's session of the teller is closed")
    public void theProvidersSessionIsClosed() {
        await().atMost(AT_ONCE).until(() -> this.providers.closed() == 1);
    }

    @Then("the teller received {int} rows in {int} chunks, in order")
    public void theTellerReceivedRowsInChunks(final int rows, final int chunkCount) {
        assertThat(this.chunks).hasSize(chunkCount);
        final List<Integer> received = new ArrayList<>();
        this.chunks.forEach(chunk -> chunk.path("rows").forEach(row -> received.add(row.path(0).asInt())));
        assertThat(received).hasSize(rows).isSorted().startsWith(1).endsWith(rows);
        assertThat(this.chunks.getLast().path("hasMore").booleanValue()).isFalse();
    }

    @Then("the result is closed, so its handle is unknown afterwards")
    public void theResultIsClosed() {
        final int handle = this.chunks.getFirst().path("resultSetHandle").asInt();
        assertThat(errorText(client(TELLER).request(Map.of("command", "closeResultSet", "resultSetHandle", handle))))
                .startsWith("E-GW-55:");
    }

    @Then("the batch answers the row counts {int} and {int}")
    public void theBatchAnswers(final int first, final int second) {
        assertThat(this.batch.path("responseData").path("rowCounts").path(0).asLong()).isEqualTo(first);
        assertThat(this.batch.path("responseData").path("rowCounts").path(1).asLong()).isEqualTo(second);
    }

    @Then("the prepared statement answers the row count {int} each time")
    public void thePreparedStatementAnswers(final int count) {
        assertThat(this.preparedRuns).hasSize(2).allSatisfy(run -> assertThat(run.path("responseData")
                .path("rowCount").asLong()).isEqualTo(count));
    }

    @Then("the accounts {int} and {int} hold {int} and {int}")
    public void theAccountsHold(final int first, final int second, final int firstBalance, final int secondBalance)
            throws SQLException {
        assertThat(balance(first)).isEqualByComparingTo(java.math.BigDecimal.valueOf(firstBalance));
        assertThat(balance(second)).isEqualByComparingTo(java.math.BigDecimal.valueOf(secondBalance));
    }

    @Then("the session's attributes are autocommit false and current schema {string}")
    public void theSessionsAttributesAre(final String schema) {
        final JsonNode attributes = ok(client(TELLER).request(Map.of("command", "getAttributes")))
                .path("responseData").path("attributes");
        assertThat(attributes.path("autocommit").booleanValue()).isFalse();
        assertThat(attributes.path("currentSchema").asString()).isEqualTo(schema);
    }

    @Then("the account {int} exists and the account {int} does not")
    public void theAccountExists(final int existing, final int missing) throws SQLException {
        assertThat(balance(existing)).isNotNull();
        assertThat(balance(missing)).isNull();
    }

    @Then("the answer lists the table {string}")
    public void theAnswerListsTheTable(final String table) {
        final List<String> values = new ArrayList<>();
        this.answer.path("responseData").path("resultSet").path("rows")
                .forEach(row -> row.forEach(value -> values.add(value.asString())));
        assertThat(values).contains(table);
    }

    @Then("the statement ends within {int} seconds with an error whose SQLSTATE is {string}")
    public void theStatementEnds(final int seconds, final String sqlState) {
        assertThat(this.answer.path("status").asString()).isEqualTo("error");
        assertThat(this.answer.path("exception").path("sqlState").asString()).isEqualTo(sqlState);
        assertThat(this.cancelledAfter).isLessThanOrEqualTo(seconds);
    }

    @Then("the teller's session still answers {string}")
    public void theTellersSessionStillAnswers(final String sql) {
        ok(client(TELLER).next(NeutralProtocolClient.ANSWER));
        ok(client(TELLER).request(execute(sql)));
    }

    @Then("the instance has no open session")
    public void theInstanceHasNoOpenSession() {
        await().atMost(AT_ONCE).until(() -> this.keeper.openSessions() == 0);
    }

    @Then("the gateway ends the session with a message that carries the error code {string}")
    public void theGatewayEndsTheSession(final String code) {
        final JsonNode ended = client(TELLER).next(AT_ONCE);
        assertThat(ended.path("event").asString()).isEqualTo("sessionEnded");
        assertThat(errorText(ended)).startsWith(code + ":");
    }

    @Then("the login is refused with SQLSTATE {string} and the error code {string}")
    public void theLoginIsRefusedWithSqlState(final String sqlState, final String code) {
        assertThat(this.login.path("exception").path("sqlState").asString()).isEqualTo(sqlState);
        assertThat(errorText(this.login)).startsWith(code + ":");
    }

    @Then("the instance counts {int} open session of each protocol")
    public void theInstanceCountsOpenSessions(final int open) {
        assertThat(this.keeper.openSessions("postgresql")).isEqualTo(open);
        assertThat(this.keeper.openSessions(NeutralProtocolSessionServerUseCase.PROTOCOL)).isEqualTo(open);
    }

    @Then("the idle teller's session ends at once with a message that carries the error code {string}")
    public void theIdleTellersSessionEnds(final String code) {
        final JsonNode ended = client(IDLE).next(AT_ONCE);
        assertThat(ended.path("event").asString()).isEqualTo("sessionEnded");
        assertThat(errorText(ended)).startsWith(code + ":");
    }

    @Then("the commit succeeds, and then the other teller's session ends with {string}")
    public void theCommitSucceeds(final String code) {
        ok(this.commit);
        assertThat(errorText(client(OTHER).next(AT_ONCE))).startsWith(code + ":");
        await().atMost(AT_ONCE).until(this.drained::isDone);
    }

    private JsonNode logInAsTeller(final String name, final int version) {
        return connect(name).request(tellerLogin(version));
    }

    private void logInWithToken(final String client, final String role) {
        startWithStandIns();
        this.token = this.realm.accessToken(client, Set.of(StandInIdentityProvider.DATABASE_SCOPE));
        this.login = connect(TELLER).request(tokenLogin(role));
    }

    private Map<String, Object> tellerLogin(final int version) {
        final Map<String, Object> message = new HashMap<>();
        message.put("command", "login");
        message.put("protocolVersion", version);
        message.put("database", REWIND_BANK);
        message.put("user", TellerDatabase.ROLE);
        message.put("password", this.teller.password());
        return message;
    }

    private Map<String, Object> tokenLogin(final String role) {
        return Map.of("command", "login", "protocolVersion", 1, "database", REWIND_BANK, "user", role,
                "accessToken", this.token);
    }

    private static Map<String, Object> execute(final String sql) {
        final Map<String, Object> message = new HashMap<>();
        message.put("command", "execute");
        message.put("sqlText", sql);
        return message;
    }

    private NeutralProtocolClient connect(final String name) {
        final NeutralProtocolClient client = NeutralProtocolClient.connect(instance().port());
        this.clients.put(name, client);
        return client;
    }

    private NeutralProtocolClient client(final String name) {
        return this.clients.get(name);
    }

    /** Starts the instance with the stand-ins of the token scenarios: the realm, its admission, and the provider. */
    private void startWithStandIns() {
        instance();
        this.providers.standIn();
    }

    private ProtocolSessionKeeperUseCase keeper() {
        if (this.keeper == null) {
            this.keeper = new ProtocolSessionKeeperUseCase(new ProtocolSessions(this.sessionLimit,
                    Duration.ofSeconds(20)), Clock.systemUTC());
        }
        return this.keeper;
    }

    private OwnWebSocketInstance instance() {
        if (this.instance == null) {
            this.providers = new RecordingProviders(this.application.getBean(DatabaseProviderLoader.class));
            final TokenLogins tokenLogins = new StandInTokenLogins(new TokenLoginAdmitterUseCase(this.realm,
                    this.realm, PasswordLogins.POSTGRESQL, this.timer, new RecordingLog(new ArrayList<>())));
            this.instance = new OwnWebSocketInstance(this.application, keeper(), new OwnWebSocketInstance.Options(
                    Set.copyOf(this.allowedOrigins), this.maxMessageSize, tokenLogins, this.providers));
        }
        return this.instance;
    }

    private java.math.BigDecimal balance(final int account) throws SQLException {
        try (Connection direct = this.teller.directly(); Statement statement = direct.createStatement();
                ResultSet rows = statement.executeQuery("SELECT balance FROM accounts.account WHERE id = "
                        + account)) {
            return rows.next() ? rows.getBigDecimal(1) : null;
        }
    }

    private static JsonNode ok(final JsonNode answer) {
        assertThat(answer.path("status").asString()).as(answer.toString()).isEqualTo("ok");
        return answer;
    }

    private static String errorText(final JsonNode answer) {
        assertThat(answer.path("status").asString()).as(answer.toString()).isEqualTo("error");
        return answer.path("exception").path("text").asString();
    }

    /** The realm's admission of token logins, as the gateway's own adapter passes it to a protocol. */
    private record StandInTokenLogins(TokenLoginAdmitterUseCase admitter) implements TokenLogins {
        @Override
        public io.github.skyglass.ddc.database.spi.TokenAdmission admit(final String user, final String password) {
            return this.admitter.admit(user, password);
        }

        @Override
        public io.github.skyglass.ddc.database.spi.TokenAdmission admitAccessToken(final String user,
                final String accessToken) {
            return this.admitter.admitAccessToken(user, accessToken);
        }

        @Override
        public io.github.skyglass.ddc.database.spi.TokenAdmission admitClientSecret(final String clientId,
                final String clientSecret) {
            return this.admitter.admitClientSecret(clientId, clientSecret);
        }
    }
}
