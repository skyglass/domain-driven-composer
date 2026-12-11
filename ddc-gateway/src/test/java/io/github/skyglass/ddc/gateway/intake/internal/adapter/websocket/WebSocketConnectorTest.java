package io.github.skyglass.ddc.gateway.intake.internal.adapter.websocket;

import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.after;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.file.Files;
import java.time.Clock;
import java.time.Duration;
import java.util.ArrayList;
import java.util.Base64;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.TreeSet;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;

import org.eclipse.jetty.server.Server;
import org.eclipse.jetty.server.ServerConnector;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import io.github.skyglass.ddc.database.spi.DatabaseProvider;
import io.github.skyglass.ddc.database.spi.MetadataQuery;
import io.github.skyglass.ddc.database.spi.ProviderEndpoint;
import io.github.skyglass.ddc.database.spi.ProviderException;
import io.github.skyglass.ddc.database.spi.ProviderSession;
import io.github.skyglass.ddc.database.spi.ResultColumn;
import io.github.skyglass.ddc.database.spi.ResultRows;
import io.github.skyglass.ddc.database.spi.StatementResult;
import io.github.skyglass.ddc.database.spi.TokenAdmission;
import io.github.skyglass.ddc.database.spi.TokenLogins;
import io.github.skyglass.ddc.gateway.ProtocolTls;
import io.github.skyglass.ddc.gateway.Secret;
import io.github.skyglass.ddc.gateway.access.RecordingLog;
import io.github.skyglass.ddc.gateway.intake.application.port.DatabaseProviderLoader;
import io.github.skyglass.ddc.gateway.intake.application.port.ProviderEndpoints;
import io.github.skyglass.ddc.gateway.intake.application.port.ReferenceDatabases;
import io.github.skyglass.ddc.gateway.intake.application.service.NeutralProtocolSessionServerUseCase;
import io.github.skyglass.ddc.gateway.intake.application.service.ProtocolSessionKeeperUseCase;
import io.github.skyglass.ddc.gateway.intake.domain.NeutralProtocolAdmission;
import io.github.skyglass.ddc.gateway.intake.domain.ProtocolSessions;
import io.github.skyglass.ddc.gateway.intake.domain.ReferenceDatabase;
import io.github.skyglass.ddc.identity.spi.AccessToken;
import io.github.skyglass.ddc.testsupport.TestCertificateAuthority;
import tools.jackson.databind.JsonNode;

/**
 * The WebSocket connector and its sessions on Jetty, with the real use case and keeper and a stand-in of the provider's
 * session, without a database: each command, each refusal, and each way a session ends.
 */
class WebSocketConnectorTest {
    private static final ReferenceDatabase BANK = new ReferenceDatabase("rewind-bank", "db", 5432, "bank",
            "postgresql");
    private static final Duration AT_ONCE = Duration.ofSeconds(5);

    private final ProviderSession providerSession = mock(ProviderSession.class);
    private final CompletableFuture<String> tokenEnd = new CompletableFuture<>();
    private final ProtocolSessionKeeperUseCase keeper = new ProtocolSessionKeeperUseCase(new ProtocolSessions(10,
            Duration.ofSeconds(2)), Clock.systemUTC());
    private final List<NeutralProtocolClient> clients = new ArrayList<>();
    private final Server jetty = new Server();
    private final ServerConnector other = new ServerConnector(this.jetty);
    private final WebSocketConnector connector;

    WebSocketConnectorTest() throws Exception {
        final DatabaseProvider provider = mock(DatabaseProvider.class);
        when(provider.name()).thenReturn("postgresql");
        when(provider.open(any(), any())).thenReturn(this.providerSession);
        final DatabaseProviderLoader providers = mock(DatabaseProviderLoader.class);
        when(providers.provider("postgresql")).thenReturn(Optional.of(provider));
        final ReferenceDatabases references = mock(ReferenceDatabases.class);
        when(references.find("rewind-bank")).thenReturn(Optional.of(BANK));
        final ProviderEndpoints endpoints = mock(ProviderEndpoints.class);
        when(endpoints.endpoint(BANK)).thenReturn(mock(ProviderEndpoint.class));
        final TokenLogins tokenLogins = mock(TokenLogins.class);
        when(tokenLogins.admitAccessToken("bank_app", "eyJ")).thenReturn(new TokenAdmission.Admitted(
                AccessToken.of("eyJ"), this.tokenEnd, () -> { }));
        final NeutralProtocolSessionServerUseCase server = new NeutralProtocolSessionServerUseCase(
                new NeutralProtocolAdmission(Set.of("https://teller.rewind-bank.example"), new TreeSet<>(Set.of(1))),
                references, "default", new NeutralProtocolSessionServerUseCase.Collaborators(providers, endpoints,
                        tokenLogins), new RecordingLog(new ArrayList<>()));
        final TestCertificateAuthority certificates = TestCertificateAuthority.shared();
        this.connector = new WebSocketConnector(server, this.keeper, ProtocolTls.server(Secret.of(Base64
                .getMimeEncoder().encodeToString(Files.readAllBytes(certificates.serverKeystore()))),
                Secret.of(certificates.keystorePassword())), new WebSocketConnector.Settings(0, 1_000, 300,
                        Duration.ofMinutes(1)));
        this.other.setPort(0);
        this.jetty.addConnector(this.other);
        this.connector.customize(this.jetty);
        this.jetty.start();
        this.connector.start();
    }

    @AfterEach
    void stop() throws Exception {
        this.clients.forEach(NeutralProtocolClient::close);
        this.jetty.stop();
    }

    @Test
    void refusesABrowserOriginAndAnswersOnlyAtItsPathOnItsOwnConnector() throws Exception {
        final NeutralProtocolClient.Handshake refused = NeutralProtocolClient.handshake(this.connector.port(),
                "https://evil.example");
        assertThat(refused.status()).isEqualTo(403);
        assertThat(refused.body()).contains("E-GW-50").contains("https://teller.rewind-bank.example");
        assertThat(NeutralProtocolClient.handshake(this.connector.port(), "https://teller.rewind-bank.example")
                .status()).isEqualTo(101);
        assertThat(NeutralProtocolClient.handshakeAt(this.connector.port(), "/other").status()).isEqualTo(404);
        try (HttpClient http = HttpClient.newHttpClient()) {
            assertThat(http.send(HttpRequest.newBuilder(URI.create("http://localhost:" + this.other.getLocalPort()
                    + WebSocketConnector.PATH)).build(), HttpResponse.BodyHandlers.discarding()).statusCode())
                    .as("the other connectors keep their own handler").isEqualTo(404);
        }
    }

    /** Trust is the client's to decide (sslmode, a pinned fingerprint), as with PostgreSQL, not the requested host's. */
    @Test
    // [utest -> dsn~websocket-connector-serves-any-host-name~1]
    void admitsAHandshakeThatNamesAHostOutsideTheCertificate() {
        assertThat(NeutralProtocolClient.handshakeNaming(this.connector.port(), "gateway-alias.example").status()).isEqualTo(101);
    }

    @Test
    void runsStatementsBatchesAndPreparedStatements() throws ProviderException {
        final ResultRows rows = rows(List.of(List.of(1)));
        when(this.providerSession.execute("SELECT 1")).thenReturn(new StatementResult.Rows(rows));
        when(this.providerSession.execute("UPDATE t SET a = 1")).thenReturn(new StatementResult.UpdateCount(2));
        when(this.providerSession.execute("SELEC 1")).thenThrow(new ProviderException("42601", "syntax error",
                null));
        when(this.providerSession.executeBatch(List.of("INSERT 1", "INSERT 2"))).thenReturn(new long[] { 1, 1 });
        final ProviderSession.PreparedStatement prepared = mock(ProviderSession.PreparedStatement.class);
        when(this.providerSession.prepare("UPDATE t SET a = ?")).thenReturn(prepared);
        when(prepared.execute(List.of(5L))).thenReturn(new StatementResult.UpdateCount(1));
        final NeutralProtocolClient client = loggedIn();

        assertThat(data(client.request(execute("SELECT 1"))).path("resultSet").path("rows").path(0).path(0).asInt())
                .isEqualTo(1);
        assertThat(data(client.request(execute("UPDATE t SET a = 1"))).path("rowCount").asLong()).isEqualTo(2);
        assertThat(client.request(execute("SELEC 1")).path("exception").path("sqlState").asString())
                .isEqualTo("42601");
        assertThat(data(client.request(Map.of("command", "executeBatch", "sqlTexts", List.of("INSERT 1",
                "INSERT 2")))).path("rowCounts").size()).isEqualTo(2);
        final int handle = data(client.request(Map.of("command", "createPreparedStatement", "sqlText",
                "UPDATE t SET a = ?"))).path("statementHandle").asInt();
        assertThat(data(client.request(Map.of("command", "executePreparedStatement", "statementHandle", handle,
                "parameters", List.of(List.of(5))))).path("rowCount").asLong()).isEqualTo(1);
        assertThat(client.request(Map.of("command", "closePreparedStatement", "statementHandle", handle))
                .path("status").asString()).isEqualTo("ok");
    }

    @Test
    void answersHandlesAttributesTransactionsAndMetadataAndEndsOnADisconnect() throws ProviderException {
        final ResultRows tables = rows(List.of(List.of("account")));
        when(this.providerSession.metadata(new MetadataQuery.Tables(null, "accounts", null, List.of())))
                .thenReturn(tables);
        when(this.providerSession.currentSchema()).thenReturn("accounts");
        final NeutralProtocolClient client = loggedIn();
        assertThat(error(client.request(Map.of("command", "fetch", "resultSetHandle", 9, "numRows", 10))))
                .startsWith("E-GW-55");
        assertThat(error(client.request(Map.of("command", "closeResultSet", "resultSetHandle", 9))))
                .startsWith("E-GW-55");
        assertThat(data(client.request(Map.of("command", "setAttributes", "attributes", Map.of("autocommit", false,
                "currentSchema", "accounts")))).path("attributes").path("autocommit").booleanValue()).isFalse();
        assertThat(data(client.request(Map.of("command", "getAttributes"))).path("attributes")
                .path("currentSchema").asString()).isEqualTo("accounts");
        assertThat(client.request(Map.of("command", "commit")).path("status").asString()).isEqualTo("ok");
        assertThat(client.request(Map.of("command", "rollback")).path("status").asString()).isEqualTo("ok");
        assertThat(data(client.request(Map.of("command", "getMetadata", "metadataType", "tables", "schemaPattern",
                "accounts"))).path("resultSet").path("rows").path(0).path(0).asString()).isEqualTo("account");
        assertThat(client.request(Map.of("command", "cancel")).path("status").asString()).isEqualTo("ok");
        verify(this.providerSession).cancel();
        assertThat(error(client.request(Map.of("command", "execute")))).startsWith("E-GW-54")
                .contains("sqlText");
        assertThat(error(client.request(Map.of("command", "login", "protocolVersion", 1, "user", "teller",
                "password", "pw")))).contains("second login");
        client.send("{\"command\":\"disconnect\"}");
        assertThat(client.closed(AT_ONCE).status()).isEqualTo(1000);
        verify(this.providerSession).close();
    }

    @Test
    void endsASessionWhoseFirstMessageIsNoLoginAndKeepsOneWithAMalformedMessage() {
        final NeutralProtocolClient early = connect();
        early.send("{\"command\":\"execute\",\"sqlText\":\"SELECT 1\"}");
        assertThat(ended(early)).startsWith("E-GW-52");
        assertThat(early.closed(AT_ONCE).status()).isEqualTo(1008);
        final NeutralProtocolClient careless = connect();
        careless.send("not json");
        assertThat(error(careless.next(AT_ONCE))).startsWith("E-GW-54");
        careless.send("{\"command\":\"login\",\"protocolVersion\":9,\"user\":\"teller\",\"password\":\"pw\"}");
        assertThat(ended(careless)).startsWith("E-GW-51");
        assertThat(careless.closed(AT_ONCE).status()).isEqualTo(1008);
        assertThat(this.keeper.openSessions()).isZero();
    }

    @Test
    void endsASessionThatSendsAMessageAboveTheLimit() {
        final NeutralProtocolClient client = loggedIn();
        client.send("{\"command\":\"execute\",\"sqlText\":\"" + "x".repeat(2_000) + "\"}");
        final NeutralProtocolClient.Closed closed = client.closed(AT_ONCE);
        assertThat(closed.status()).isEqualTo(1009);
        assertThat(closed.reason()).startsWith("E-GW-53");
    }

    // [utest -> dsn~websocket-sessions-slow-a-fast-client-down~1]
    @Test
    void slowsAClientThatLeavesTooManyMessagesWaitingDownAndAnswersThemAll() throws Exception {
        final CountDownLatch release = new CountDownLatch(1);
        when(this.providerSession.execute("SELECT pg_sleep(60)")).thenAnswer(invocation -> {
            release.await(30, TimeUnit.SECONDS);
            return new StatementResult.UpdateCount(0);
        });
        final NeutralProtocolClient client = loggedIn();
        final int sent = 20;
        for (int message = 0; message < sent; message++) {
            client.send("{\"command\":\"execute\",\"sqlText\":\"SELECT pg_sleep(60)\"}");
        }
        verify(this.providerSession, after(500).times(1)).execute("SELECT pg_sleep(60)");
        release.countDown();
        for (int message = 0; message < sent; message++) {
            assertThat(data(client.next(AT_ONCE)).path("rowCount").asLong()).isZero();
        }
        assertThat(data(client.request(Map.of("command", "getAttributes"))).path("attributes").isObject()).isTrue();
    }

    @Test
    void endsATokenSessionWhenItsTokenExpiresAndAnIdleSessionWhenTheInstanceDrains() {
        final NeutralProtocolClient token = connect();
        assertThat(token.request(Map.of("command", "login", "protocolVersion", 1, "database", "rewind-bank", "user",
                "bank_app", "accessToken", "eyJ")).path("status").asString()).isEqualTo("ok");
        this.tokenEnd.complete("E-GW-35: The token expired.");
        assertThat(ended(token)).startsWith("E-GW-35");
        final NeutralProtocolClient idle = loggedIn();
        this.keeper.drain();
        assertThat(ended(idle)).startsWith("E-GW-42");
        assertThat(idle.closed(AT_ONCE).status()).isEqualTo(1001);
    }

    // [utest -> dsn~autocommit-results-stream-with-a-cursor~1]
    @Test
    void releasesTheOpenResultOfASessionThatSentNothingForTheIdleCursorTimeout() throws ProviderException {
        final ResultRows rows = rows(List.of(List.of(1)));
        when(this.providerSession.execute("SELECT id")).thenReturn(new StatementResult.Rows(rows));
        final NeutralProtocolClient client = loggedIn();
        assertThat(data(client.request(Map.of("command", "execute", "sqlText", "SELECT id", "fetchSize", 1)))
                .path("resultSet").path("resultSetHandle").asInt()).isPositive();
        assertThat(this.connector.idleCursorCheck()).isEqualTo(Duration.ofSeconds(10));
        when(this.providerSession.releaseIdleResult(anyLong())).thenReturn(ProviderSession.IdleRelease.RELEASED);
        this.connector.releaseIdleResults(java.time.Instant.now());
        this.connector.releaseIdleResults(java.time.Instant.now().plusSeconds(31));
        await().atMost(AT_ONCE).untilAsserted(() -> verify(this.providerSession).releaseIdleResult(16L * 1024 * 1024));
        verify(this.providerSession, times(1)).releaseIdleResult(anyLong());

        doThrow(new ProviderException("08006", "the connection broke", null))
                .when(this.providerSession).releaseIdleResult(anyLong());
        this.connector.releaseIdleResults(java.time.Instant.now().plusSeconds(31));
        assertThat(ended(client)).isEqualTo("the connection broke");
        await().atMost(AT_ONCE).untilAsserted(() -> verify(this.providerSession).close());
        this.connector.releaseIdleResults(java.time.Instant.now().plusSeconds(31));
        verify(this.providerSession, times(2)).releaseIdleResult(anyLong());
    }

    @Test
    void closesTheProviderSessionOfAConnectionThatDrops() {
        final NeutralProtocolClient client = loggedIn();
        client.abort();
        await().atMost(AT_ONCE).untilAsserted(() -> verify(this.providerSession).close());
        await().atMost(AT_ONCE).until(() -> this.keeper.openSessions() == 0);
    }

    @Test
    void runsAsTheLastPhaseAndClosesItsConnectorWhenItStops() {
        assertThat(this.connector.isRunning()).isTrue();
        assertThat(this.connector.getPhase()).isEqualTo(Integer.MAX_VALUE);
        final int port = this.connector.port();
        this.connector.stop();
        assertThat(this.connector.isRunning()).isFalse();
        assertThat(this.connector.port()).isNotEqualTo(port);
    }

    private NeutralProtocolClient loggedIn() {
        final NeutralProtocolClient client = connect();
        final JsonNode loggedIn = client.request(Map.of("command", "login", "protocolVersion", 1, "database",
                "rewind-bank", "user", "teller", "password", "pw"));
        assertThat(data(loggedIn).path("provider").asString()).isEqualTo("postgresql");
        return client;
    }

    private NeutralProtocolClient connect() {
        final NeutralProtocolClient client = NeutralProtocolClient.connect(this.connector.port());
        this.clients.add(client);
        return client;
    }

    private static Map<String, Object> execute(final String sql) {
        return Map.of("command", "execute", "sqlText", sql);
    }

    private static JsonNode data(final JsonNode answer) {
        assertThat(answer.path("status").asString()).as(answer.toString()).isEqualTo("ok");
        return answer.path("responseData");
    }

    private static String error(final JsonNode answer) {
        assertThat(answer.path("status").asString()).as(answer.toString()).isEqualTo("error");
        return answer.path("exception").path("text").asString();
    }

    private static String ended(final NeutralProtocolClient client) {
        final JsonNode ended = client.next(AT_ONCE);
        assertThat(ended.path("event").asString()).as(ended.toString()).isEqualTo("sessionEnded");
        return ended.path("exception").path("text").asString();
    }

    private static ResultRows rows(final List<List<Object>> chunk) throws ProviderException {
        final ResultRows rows = mock(ResultRows.class);
        when(rows.columns()).thenReturn(List.of(new ResultColumn("value", "INTEGER", "int4", 10, 0, false)));
        when(rows.fetch(anyInt())).thenReturn(chunk);
        return rows;
    }
}
