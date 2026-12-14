package io.github.skyglass.ddc.gateway.intake.internal.adapter.websocket;

import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.after;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.doThrow;
import static org.mockito.ArgumentMatchers.anyString;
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
import io.github.skyglass.ddc.database.spi.PasswordAdmission;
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
    private final NeutralProtocolSessionServerUseCase server;

    WebSocketConnectorTest() throws Exception {
        final DatabaseProvider provider = mock(DatabaseProvider.class);
        when(provider.name()).thenReturn("postgresql");
        when(provider.open(any(), any())).thenReturn(this.providerSession);
        final DatabaseProviderLoader providers = mock(DatabaseProviderLoader.class);
        when(providers.provider("postgresql")).thenReturn(Optional.of(provider));
        final ReferenceDatabases references = mock(ReferenceDatabases.class);
        when(references.find("rewind-bank")).thenReturn(Optional.of(BANK));
        final ProviderEndpoints endpoints = mock(ProviderEndpoints.class);
        final ProviderEndpoint endpoint = mock(ProviderEndpoint.class);
        when(endpoints.endpoint(BANK)).thenReturn(endpoint);
        final TokenLogins tokenLogins = mock(TokenLogins.class);
        when(tokenLogins.admitPasswordLogin(anyString())).thenReturn(PasswordAdmission.admitted());
        when(tokenLogins.admitAccessToken("bank_app", "eyJ")).thenReturn(new TokenAdmission.Admitted(
                AccessToken.of("eyJ"), this.tokenEnd, () -> { }));
        this.server = new NeutralProtocolSessionServerUseCase(
                new NeutralProtocolAdmission(Set.of("https://teller.rewind-bank.example"), new TreeSet<>(Set.of(1))),
                references, "default", new NeutralProtocolSessionServerUseCase.Collaborators(providers, endpoints,
                        tokenLogins), new RecordingLog(new ArrayList<>()));
        final TestCertificateAuthority certificates = TestCertificateAuthority.shared();
        this.connector = new WebSocketConnector(this.server, this.keeper, ProtocolTls.server(Secret.of(Base64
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
        assertThat(refused.body()).contains("E-DDC-50").contains("https://teller.rewind-bank.example");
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
                .startsWith("E-DDC-55");
        assertThat(error(client.request(Map.of("command", "closeResultSet", "resultSetHandle", 9))))
                .startsWith("E-DDC-55");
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
        assertThat(error(client.request(Map.of("command", "execute")))).startsWith("E-DDC-54")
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
        assertThat(ended(early)).startsWith("E-DDC-52");
        assertThat(early.closed(AT_ONCE).status()).isEqualTo(1008);
        final NeutralProtocolClient careless = connect();
        careless.send("not json");
        assertThat(error(careless.next(AT_ONCE))).startsWith("E-DDC-54");
        careless.send("{\"command\":\"login\",\"protocolVersion\":9,\"user\":\"teller\",\"password\":\"pw\"}");
        assertThat(ended(careless)).startsWith("E-DDC-51");
        assertThat(careless.closed(AT_ONCE).status()).isEqualTo(1008);
        assertThat(this.keeper.openSessions()).isZero();
    }

    @Test
    void endsASessionThatSendsAMessageAboveTheLimit() {
        final NeutralProtocolClient client = loggedIn();
        client.send("{\"command\":\"execute\",\"sqlText\":\"" + "x".repeat(2_000) + "\"}");
        final NeutralProtocolClient.Closed closed = client.closed(AT_ONCE);
        assertThat(closed.status()).isEqualTo(1009);
        assertThat(closed.reason()).startsWith("E-DDC-53");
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
        this.tokenEnd.complete("E-DDC-35: The token expired.");
        assertThat(ended(token)).startsWith("E-DDC-35");
        final NeutralProtocolClient idle = loggedIn();
        this.keeper.drain();
        assertThat(ended(idle)).startsWith("E-DDC-42");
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
    void readsTheNextChunkAheadAndAnswersTheNextFetchWithIt() throws ProviderException {
        final ResultRows rows = rows(List.of(List.of(1), List.of(2)));
        when(rows.fetch(anyInt())).thenReturn(List.of(List.of(1), List.of(2))).thenReturn(List.of(List.of(3),
                List.of(4))).thenReturn(List.of(List.of(5), List.of(6))).thenReturn(List.of(List.of(7)));
        when(this.providerSession.execute("SELECT id")).thenReturn(new StatementResult.Rows(rows));
        final NeutralProtocolClient client = loggedIn();
        final int handle = data(client.request(Map.of("command", "execute", "sqlText", "SELECT id", "fetchSize", 2)))
                .path("resultSet").path("resultSetHandle").asInt();

        assertThat(values(client.request(fetch(handle, 2)))).containsExactly(3, 4);
        await().atMost(AT_ONCE).untilAsserted(() -> verify(rows, times(4)).fetch(2));
        assertThat(values(client.request(fetch(handle, 2)))).containsExactly(5, 6);
        final JsonNode last = data(client.request(fetch(handle, 2))).path("resultSet");
        assertThat(last.path("rows").path(0).path(0).asInt()).isEqualTo(7);
        assertThat(last.path("hasMore").asBoolean()).isFalse();
        verify(rows, times(4)).fetch(2);
    }

    @Test
    void answersTheNextFetchWithTheRefusalOfTheChunkReadAhead() throws ProviderException {
        final ResultRows rows = rows(List.of(List.of(1)));
        when(rows.fetch(anyInt())).thenReturn(List.of(List.of(1))).thenReturn(List.of(List.of(2))).thenThrow(
                new ProviderException("57014", "canceling statement due to user request", null));
        when(this.providerSession.execute("SELECT id")).thenReturn(new StatementResult.Rows(rows));
        final NeutralProtocolClient client = loggedIn();
        final int handle = data(client.request(Map.of("command", "execute", "sqlText", "SELECT id", "fetchSize", 1)))
                .path("resultSet").path("resultSetHandle").asInt();

        assertThat(values(client.request(fetch(handle, 1)))).containsExactly(2);
        final JsonNode refused = client.request(fetch(handle, 1));
        assertThat(error(refused)).isEqualTo("canceling statement due to user request");
        assertThat(refused.path("exception").path("sqlState").asString()).isEqualTo("57014");
    }

    @Test
    void dropsTheChunkReadAheadWhenTheResultIsClosedByTheClientOrForItsIdleness() throws ProviderException {
        final java.util.concurrent.atomic.AtomicInteger read = new java.util.concurrent.atomic.AtomicInteger();
        final ResultRows rows = rows(List.of(List.of(0)));
        when(rows.fetch(anyInt())).thenAnswer(call -> List.of(List.of(read.incrementAndGet())));
        when(this.providerSession.execute("SELECT id")).thenReturn(new StatementResult.Rows(rows));
        final NeutralProtocolClient client = loggedIn();
        final int closed = data(client.request(Map.of("command", "execute", "sqlText", "SELECT id", "fetchSize", 1)))
                .path("resultSet").path("resultSetHandle").asInt();
        assertThat(values(client.request(fetch(closed, 1)))).containsExactly(2);
        await().atMost(AT_ONCE).until(() -> read.get() == 4);
        data(client.request(Map.of("command", "closeResultSet", "resultSetHandle", closed)));
        verify(rows).close();
        assertThat(client.request(fetch(closed, 1)).path("status").asString()).isEqualTo("error");

        final int idle = data(client.request(Map.of("command", "execute", "sqlText", "SELECT id", "fetchSize", 1)))
                .path("resultSet").path("resultSetHandle").asInt();
        assertThat(values(client.request(fetch(idle, 1)))).containsExactly(6);
        await().atMost(AT_ONCE).until(() -> read.get() == 8);
        when(this.providerSession.releaseIdleResult(anyLong())).thenReturn(ProviderSession.IdleRelease.CLOSED);
        this.connector.releaseIdleResults(java.time.Instant.now().plusSeconds(31));
        await().atMost(AT_ONCE).untilAsserted(() -> verify(this.providerSession).releaseIdleResult(anyLong()));
        assertThat(values(client.request(fetch(idle, 1)))).containsExactly(9);
    }

    // [utest -> dsn~result-chunks-travel-ahead-of-fetches~1]
    @Test
    void answersAFetchWhoseChunkIsReadyAtOnceUnlessACommandWaits() throws ProviderException {
        final ResultRows numbers = rows(List.of(List.of(1)));
        when(numbers.fetch(anyInt())).thenReturn(List.of(List.of(2))).thenReturn(List.of(List.of(3)))
                .thenReturn(List.of(List.of(4))).thenReturn(List.of(List.of(5))).thenReturn(List.of(List.of(6)));
        when(this.providerSession.execute("SELECT id")).thenReturn(new StatementResult.Rows(numbers));
        when(this.providerSession.execute("SELECT 1")).thenReturn(new StatementResult.UpdateCount(0));
        final List<Runnable> turns = new ArrayList<>();
        final WebSocketSession queued = new WebSocketSession(this.server, this.keeper, new WebSocketConnector.Settings(
                0, 1_000, 300, Duration.ofMinutes(1)), turns::add);
        final List<String> answers = new ArrayList<>();
        final org.eclipse.jetty.websocket.api.Session connection = mock(org.eclipse.jetty.websocket.api.Session.class);
        when(connection.isOpen()).thenReturn(true);
        doAnswer(call -> {
            answers.add(call.getArgument(0));
            call.<org.eclipse.jetty.websocket.api.Callback>getArgument(1).succeed();
            return null;
        }).when(connection).sendText(any(), any());
        queued.onWebSocketOpen(connection);
        queued.onWebSocketPartialText("{\"command\":\"login\",\"protocolVersion\":1,\"database\":\"rewind-bank\","
                + "\"user\":\"teller\",\"password\":\"pw\"}", true);
        queued.onWebSocketPartialText("{\"command\":\"execute\",\"sqlText\":\"SELECT id\",\"fetchSize\":1}",
                true);
        runAll(turns);
        final int handle = new tools.jackson.databind.ObjectMapper().readTree(answers.get(1)).path("responseData")
                .path("resultSet").path("resultSetHandle").asInt();
        final String fetch = "{\"command\":\"fetch\",\"resultSetHandle\":" + handle + ",\"numRows\":1}";

        queued.onWebSocketPartialText(fetch, true);
        runAll(turns);
        assertThat(answers.get(2)).contains("[[3]]");
        queued.onWebSocketPartialText(fetch, true);
        assertThat(answers).as("the chunk read ahead goes out before the queue runs").hasSize(4);
        assertThat(answers.get(3)).contains("[[4]]");
        runAll(turns);
        queued.onWebSocketPartialText("{\"command\":\"execute\",\"sqlText\":\"SELECT 1\"}", true);
        queued.onWebSocketPartialText(fetch, true);
        assertThat(answers).as("a fetch behind a waiting command waits its turn").hasSize(4);
        runAll(turns);
        assertThat(answers).hasSize(6);
        assertThat(answers.get(4)).contains("rowCount");
        assertThat(answers.get(5)).contains("[[5]]");
    }

    // [utest -> dsn~result-chunks-travel-ahead-of-fetches~1]
    @Test
    void keepsReadingAheadWhenTheClientSendsTheNextFetchesEarly() throws ProviderException {
        final ResultRows numbers = rows(List.of(List.of(1)));
        when(numbers.fetch(anyInt())).thenReturn(List.of(List.of(2))).thenReturn(List.of(List.of(3)))
                .thenReturn(List.of(List.of(4))).thenReturn(List.of(List.of(5)));
        when(this.providerSession.execute("SELECT id")).thenReturn(new StatementResult.Rows(numbers));
        final List<Runnable> turns = new ArrayList<>();
        final WebSocketSession session = new WebSocketSession(this.server, this.keeper, new WebSocketConnector.Settings(
                0, 1_000, 300, Duration.ofMinutes(1)), turns::add);
        final List<String> answers = new ArrayList<>();
        final org.eclipse.jetty.websocket.api.Session connection = mock(org.eclipse.jetty.websocket.api.Session.class);
        when(connection.isOpen()).thenReturn(true);
        doAnswer(call -> {
            answers.add(call.getArgument(0));
            call.<org.eclipse.jetty.websocket.api.Callback>getArgument(1).succeed();
            return null;
        }).when(connection).sendText(any(), any());
        session.onWebSocketOpen(connection);
        session.onWebSocketPartialText("{\"command\":\"login\",\"protocolVersion\":1,\"database\":\"rewind-bank\","
                + "\"user\":\"teller\",\"password\":\"pw\"}", true);
        session.onWebSocketPartialText("{\"command\":\"execute\",\"sqlText\":\"SELECT id\",\"fetchSize\":1}",
                true);
        runAll(turns);
        final int handle = new tools.jackson.databind.ObjectMapper().readTree(answers.get(1)).path("responseData")
                .path("resultSet").path("resultSetHandle").asInt();
        final String fetch = "{\"command\":\"fetch\",\"resultSetHandle\":" + handle + ",\"numRows\":1}";

        session.onWebSocketPartialText(fetch, true);
        session.onWebSocketPartialText(fetch, true);
        runAll(turns);

        verify(numbers, times(5)).fetch(1);
        assertThat(answers.subList(2, 4)).satisfiesExactly(first -> assertThat(first).contains("[[3]]"),
                second -> assertThat(second).contains("[[4]]"));
        session.onWebSocketPartialText(fetch, true);
        assertThat(answers).as("the chunk read ahead after the early fetch goes out at once").hasSize(5);
        assertThat(answers.get(4)).contains("[[5]]");
    }

    @Test
    void encodesAChunkReadAheadOnTheQueueWhenItHasArraysOrTheThreadsRefuseIt() throws ProviderException {
        final ResultRows numbers = rows(List.of(List.of(1)));
        when(numbers.fetch(anyInt())).thenReturn(List.of(List.of(2))).thenReturn(List.of(List.of(3)));
        final ResultRows arrays = rows(java.util.Collections.singletonList(java.util.Collections.singletonList(null)));
        when(arrays.columns()).thenReturn(List.of(new ResultColumn("tags", "ARRAY", "_text", 0, 0, true)));
        when(arrays.fetch(anyInt())).thenReturn(java.util.Collections.singletonList(java.util.Collections
                .singletonList(null)));
        when(this.providerSession.execute("SELECT id")).thenReturn(new StatementResult.Rows(numbers));
        when(this.providerSession.execute("SELECT tags")).thenReturn(new StatementResult.Rows(arrays));
        final List<Runnable> turns = new ArrayList<>();
        final WebSocketSession session = new WebSocketSession(this.server, this.keeper, new WebSocketConnector.Settings(
                0, 1_000, 300, Duration.ofMinutes(1)), task -> {
                    if (task instanceof java.util.concurrent.CompletableFuture.AsynchronousCompletionTask) {
                        throw new java.util.concurrent.RejectedExecutionException("busy");
                    }
                    turns.add(task);
                });
        final List<String> answers = new ArrayList<>();
        final org.eclipse.jetty.websocket.api.Session connection = mock(org.eclipse.jetty.websocket.api.Session.class);
        when(connection.isOpen()).thenReturn(true);
        doAnswer(call -> {
            answers.add(call.getArgument(0));
            call.<org.eclipse.jetty.websocket.api.Callback>getArgument(1).succeed();
            return null;
        }).when(connection).sendText(any(), any());
        session.onWebSocketOpen(connection);
        session.onWebSocketPartialText("{\"command\":\"login\",\"protocolVersion\":1,\"database\":\"rewind-bank\","
                + "\"user\":\"teller\",\"password\":\"pw\"}", true);
        session.onWebSocketPartialText("{\"command\":\"execute\",\"sqlText\":\"SELECT id\",\"fetchSize\":1}", true);
        session.onWebSocketPartialText("{\"command\":\"execute\",\"sqlText\":\"SELECT tags\",\"fetchSize\":1}",
                true);
        runAll(turns);
        final tools.jackson.databind.ObjectMapper json = new tools.jackson.databind.ObjectMapper();
        final int number = json.readTree(answers.get(1)).path("responseData").path("resultSet").path("resultSetHandle")
                .asInt();
        final int array = json.readTree(answers.get(2)).path("responseData").path("resultSet").path("resultSetHandle")
                .asInt();

        session.onWebSocketPartialText("{\"command\":\"fetch\",\"resultSetHandle\":" + number + ",\"numRows\":1}",
                true);
        runAll(turns);
        session.onWebSocketPartialText("{\"command\":\"fetch\",\"resultSetHandle\":" + number + ",\"numRows\":1}",
                true);
        session.onWebSocketPartialText("{\"command\":\"fetch\",\"resultSetHandle\":" + array + ",\"numRows\":1}",
                true);
        runAll(turns);
        session.onWebSocketPartialText("{\"command\":\"fetch\",\"resultSetHandle\":" + array + ",\"numRows\":1}",
                true);
        runAll(turns);

        assertThat(json.readTree(answers.get(4)).path("responseData").path("resultSet").path("rows").path(0).path(0)
                .asInt()).isEqualTo(3);
        assertThat(answers.subList(3, 7)).allMatch(answer -> answer.contains("\"status\":\"ok\""));
        assertThat(json.readTree(answers.get(6)).path("responseData").path("resultSet").path("rows").path(0).path(0)
                .isNull()).isTrue();
        verify(arrays, times(3)).fetch(1);
    }

    @Test
    void readsNoChunkAheadWhenTheClientSentAnotherCommandFirstAndJoinsAMessageInParts() throws ProviderException {
        final ResultRows rows = rows(List.of(List.of(1)));
        when(this.providerSession.execute("SELECT id")).thenReturn(new StatementResult.Rows(rows));
        final List<Runnable> turns = new ArrayList<>();
        final WebSocketSession session = new WebSocketSession(this.server, this.keeper, new WebSocketConnector.Settings(
                0, 1_000, 300, Duration.ofMinutes(1)), turns::add);
        final List<String> answers = new ArrayList<>();
        final org.eclipse.jetty.websocket.api.Session connection = mock(org.eclipse.jetty.websocket.api.Session.class);
        when(connection.isOpen()).thenReturn(true);
        doAnswer(call -> {
            answers.add(call.getArgument(0));
            call.<org.eclipse.jetty.websocket.api.Callback>getArgument(1).succeed();
            return null;
        }).when(connection).sendText(any(), any());
        session.onWebSocketOpen(connection);
        session.onWebSocketPartialText("{\"command\":\"login\",\"protocolVersion\":1,", false);
        session.onWebSocketPartialText("\"database\":\"rewind-bank\",\"user\":\"teller\",\"password\":\"pw\"}", true);
        session.onWebSocketPartialText("{\"command\":\"execute\",\"sqlText\":\"SELECT id\",\"fetchSize\":1}", true);
        runAll(turns);
        final int handle = new tools.jackson.databind.ObjectMapper().readTree(answers.get(1)).path("responseData")
                .path("resultSet").path("resultSetHandle").asInt();

        session.onWebSocketPartialText("{\"command\":\"fetch\",\"resultSetHandle\":" + handle
                + ",\"numRows\":1}", true);
        session.onWebSocketPartialText("{\"command\":\"getAttributes\"}", true);
        runAll(turns);
        assertThat(answers).hasSize(4);
        verify(rows, times(2)).fetch(1);

        session.onWebSocketPartialText("{\"command\":\"fetch\",\"resultSetHandle\":" + handle
                + ",\"numRows\":1}", true);
        runAll(turns);
        verify(rows, times(5)).fetch(1);
        session.onWebSocketPartialText("{\"command\":\"closeResultSet\",\"resultSetHandle\":99}", true);
        session.onWebSocketPartialText("{\"command\":\"fetch\",\"resultSetHandle\":99,\"numRows\":1}", true);
        session.onWebSocketPartialText("{\"command\":\"fetch\",\"resultSetHandle\":" + handle
                + ",\"numRows\":1}", true);
        runAll(turns);
        assertThat(answers.subList(5, 7)).allMatch(answer -> answer.contains("\"status\":\"error\""));
        assertThat(answers.get(7)).contains("\"status\":\"ok\"");
        verify(rows, times(6)).fetch(1);

        final WebSocketSession refused = new WebSocketSession(this.server, this.keeper, new WebSocketConnector
                .Settings(0, 1_000, 300, Duration.ofMinutes(1)), turns::add);
        final org.eclipse.jetty.websocket.api.Session refusedConnection = mock(
                org.eclipse.jetty.websocket.api.Session.class);
        when(refusedConnection.isOpen()).thenReturn(true);
        refused.onWebSocketOpen(refusedConnection);
        refused.onWebSocketPartialText("{\"command\":\"login\",\"protocolVersion\":1,\"database\":\"nowhere\","
                + "\"user\":\"teller\",\"password\":\"pw\"}", true);
        refused.onWebSocketPartialText("{\"command\":\"execute\",\"sqlText\":\"SELECT id\"}", true);
        runAll(turns);
        verify(this.providerSession, times(1)).execute("SELECT id");
        verify(refusedConnection).close(anyInt(), any(), any());

        session.onWebSocketError(new org.eclipse.jetty.websocket.api.exceptions.MessageTooLargeException("too large"));
        verify(connection).close(anyInt(), any(), any());
    }

    @Test
    void keepsTheChunkReadAheadForEachOpenResultWhenTheClientFetchesFromTwoInTurn() throws Exception {
        final ResultRows first = numbered();
        final ResultRows second = numbered();
        when(this.providerSession.execute("SELECT a")).thenReturn(new StatementResult.Rows(first));
        when(this.providerSession.execute("SELECT b")).thenReturn(new StatementResult.Rows(second));
        final List<Runnable> turns = new ArrayList<>();
        final WebSocketSession session = new WebSocketSession(this.server, this.keeper, new WebSocketConnector.Settings(
                0, 1_000, 300, Duration.ofMinutes(1)), turns::add);
        final List<String> answers = new ArrayList<>();
        final org.eclipse.jetty.websocket.api.Session connection = mock(org.eclipse.jetty.websocket.api.Session.class);
        when(connection.isOpen()).thenReturn(true);
        doAnswer(call -> {
            answers.add(call.getArgument(0));
            call.<org.eclipse.jetty.websocket.api.Callback>getArgument(1).succeed();
            return null;
        }).when(connection).sendText(any(), any());
        session.onWebSocketOpen(connection);
        session.onWebSocketPartialText("{\"command\":\"login\",\"protocolVersion\":1,\"database\":\"rewind-bank\","
                + "\"user\":\"teller\",\"password\":\"pw\"}", true);
        session.onWebSocketPartialText("{\"command\":\"execute\",\"sqlText\":\"SELECT a\",\"fetchSize\":1}", true);
        session.onWebSocketPartialText("{\"command\":\"execute\",\"sqlText\":\"SELECT b\",\"fetchSize\":1}", true);
        runAll(turns);
        final tools.jackson.databind.ObjectMapper json = new tools.jackson.databind.ObjectMapper();
        final int a = json.readTree(answers.get(1)).path("responseData").path("resultSet").path("resultSetHandle").asInt();
        final int b = json.readTree(answers.get(2)).path("responseData").path("resultSet").path("resultSetHandle").asInt();

        final List<Integer> read = new ArrayList<>();
        for (final int handle : new int[] { a, b, a, b, a }) {
            session.onWebSocketPartialText("{\"command\":\"fetch\",\"resultSetHandle\":" + handle
                    + ",\"numRows\":1}", true);
            runAll(turns);
            read.add(json.readTree(answers.get(answers.size() - 1)).path("responseData").path("resultSet").path("rows")
                    .path(0).path(0).asInt());
        }
        assertThat(read).containsExactly(2, 2, 3, 3, 4);
    }

    private static ResultRows numbered() throws ProviderException {
        final java.util.concurrent.atomic.AtomicInteger next = new java.util.concurrent.atomic.AtomicInteger();
        final ResultRows rows = mock(ResultRows.class);
        when(rows.columns()).thenReturn(List.of(new ResultColumn("value", "INTEGER", "int4", 10, 0, false)));
        when(rows.fetch(anyInt())).thenAnswer(call -> List.of(List.of(next.incrementAndGet())));
        return rows;
    }

    private static void runAll(final List<Runnable> turns) {
        while (!turns.isEmpty()) {
            turns.remove(0).run();
        }
    }

    private static Map<String, Object> fetch(final int handle, final int rows) {
        return Map.of("command", "fetch", "resultSetHandle", handle, "numRows", rows);
    }

    private static List<Integer> values(final JsonNode answer) {
        final List<Integer> values = new ArrayList<>();
        data(answer).path("resultSet").path("rows").forEach(row -> values.add(row.path(0).asInt()));
        return values;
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
