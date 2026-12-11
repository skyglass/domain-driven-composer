package io.github.skyglass.ddc.jdbc;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.List;
import java.util.Properties;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;

import org.eclipse.jetty.websocket.api.Session;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.JsonNode;

// [utest -> dsn~jdbc-driver-over-the-gateway-protocol~1]
class WebSocketTransportTest {
    private static final String LOGGED_IN = "{\"status\":\"ok\",\"responseData\":{\"protocolVersion\":1,"
            + "\"provider\":\"postgresql\",\"sessionId\":\"s-1\"}}";
    private static final String OK = "{\"status\":\"ok\"}";

    private static Properties login() {
        final Properties properties = new Properties();
        properties.setProperty("user", "teller");
        properties.setProperty("password", "secret");
        return properties;
    }

    private static void answerLoginAndOk(final JsonNode message, final Session session) {
        TlsWebSocketServer.send(session, "login".equals(message.path("command").asString()) ? LOGGED_IN : OK);
    }

    @Test
    void connectsThroughTheDriverManagerAndVerifiesTheGatewaysCertificateAndHost() throws Exception {
        try (TlsWebSocketServer gateway = new TlsWebSocketServer(WebSocketTransportTest::answerLoginAndOk)) {
            final String url = "jdbc:ddc://localhost:" + gateway.port() + "/bank?sslrootcert=" + gateway.rootCert();
            try (Connection connection = DriverManager.getConnection(url, login())) {
                assertThat(connection).isInstanceOf(DdcConnection.class);
                assertThat(connection.isValid(1)).isTrue();
            }
            assertThat(gateway.received()).extracting(message -> message.path("command").asString())
                    .containsExactly("login", "getAttributes", "disconnect");
            assertThat(gateway.received().get(0).path("password").asString()).isEqualTo("secret");
            final String byAddress = "jdbc:ddc://127.0.0.1:" + gateway.port() + "/bank?sslrootcert="
                    + gateway.rootCert();
            assertThatThrownBy(() -> DriverManager.getConnection(byAddress, login()))
                    .hasMessageStartingWith("E-JDBC-4").hasMessageNotContaining("HTTP status")
                    .extracting("SQLState").isEqualTo("08001");
        }
    }

    @Test
    void trustsAPinnedFingerprintOrRequireAndRefusesAnUnknownCertificate() throws Exception {
        try (TlsWebSocketServer gateway = new TlsWebSocketServer(WebSocketTransportTest::answerLoginAndOk)) {
            final String base = "jdbc:ddc://localhost:" + gateway.port() + "/bank?";
            DriverManager.getConnection(base + "sslfingerprint=" + gateway.fingerprint(), login()).close();
            DriverManager.getConnection(base + "sslmode=require", login()).close();
            assertThatThrownBy(() -> DriverManager.getConnection(base + "sslfingerprint=00", login()))
                    .hasMessageStartingWith("E-JDBC-4");
            assertThatThrownBy(() -> DriverManager.getConnection("jdbc:ddc://localhost:" + gateway.port() + "/bank",
                    login())).hasMessageStartingWith("E-JDBC-4");
        }
    }

    @Test
    void namesTheHttpStatusOfARefusedHandshake() throws Exception {
        try (TlsWebSocketServer gateway = new TlsWebSocketServer(WebSocketTransportTest::answerLoginAndOk)) {
            gateway.refuseHandshakesWith(403);
            assertThatThrownBy(() -> DriverManager.getConnection("jdbc:ddc://localhost:" + gateway.port()
                    + "/bank?sslrootcert=" + gateway.rootCert(), login())).hasMessageStartingWith("E-JDBC-4")
                    .hasMessageContaining("the gateway answered the handshake with HTTP status 403")
                    .extracting("SQLState").isEqualTo("08001");
        }
    }

    @Test
    void stopsConnectingWhenTheThreadIsInterruptedAndKeepsTheInterrupt() throws Exception {
        try (TlsWebSocketServer gateway = new TlsWebSocketServer(WebSocketTransportTest::answerLoginAndOk)) {
            final ConnectionSettings settings = ConnectionSettings.parse("jdbc:ddc://localhost:" + gateway.port()
                    + "/bank?sslrootcert=" + gateway.rootCert(), login());
            Thread.currentThread().interrupt();
            assertThatThrownBy(() -> WebSocketTransport.connect(settings, settings.first()))
                    .hasMessageStartingWith("E-JDBC-4");
            assertThat(Thread.interrupted()).isTrue();
        }
    }

    @Test
    void refusesAGatewayThatIsNotThere() throws Exception {
        final int port;
        try (TlsWebSocketServer gateway = new TlsWebSocketServer(WebSocketTransportTest::answerLoginAndOk)) {
            port = gateway.port();
        }
        assertThatThrownBy(() -> DriverManager.getConnection("jdbc:ddc://localhost:" + port + "/bank?loginTimeout=1",
                login())).hasMessageStartingWith("E-JDBC-4").extracting("SQLState").isEqualTo("08001");
    }

    @Test
    void pipelinesCommandsAndMatchesTheAnswersInOrder() throws Exception {
        final CountDownLatch both = new CountDownLatch(2);
        try (TlsWebSocketServer gateway = new TlsWebSocketServer((message, session) -> {
            both.countDown();
            if (both.getCount() == 0) {
                TlsWebSocketServer.send(session, "{\"status\":\"ok\",\"responseData\":{\"n\":1}}");
                TlsWebSocketServer.send(session, "{\"status\":\"ok\",\"responseData\":{\"n\":2}}");
            }
        })) {
            final ConnectionSettings settings = ConnectionSettings.parse("jdbc:ddc://localhost:" + gateway.port()
                    + "/bank?sslrootcert=" + gateway.rootCert(), login());
            final WebSocketTransport transport = WebSocketTransport.connect(settings, settings.first());
            final CompletableFuture<JsonNode> first = transport.send(Json.command("getAttributes"));
            final CompletableFuture<JsonNode> second = transport.send(Json.command("getAttributes"));
            assertThat(first.get(5, TimeUnit.SECONDS).path("responseData").path("n").asInt()).isEqualTo(1);
            assertThat(second.get(5, TimeUnit.SECONDS).path("responseData").path("n").asInt()).isEqualTo(2);
            assertThat(transport.isOpen()).isTrue();
            transport.close();
            assertThat(transport.isOpen()).isFalse();
            assertThatThrownBy(() -> transport.send(Json.command("getAttributes")).get(5, TimeUnit.SECONDS))
                    .isInstanceOf(ExecutionException.class).hasCauseInstanceOf(NotSent.class);
        }
    }

    @Test
    void failsTheWaitingCommandsWhenTheGatewayEndsTheSession() throws Exception {
        try (TlsWebSocketServer gateway = new TlsWebSocketServer((message, session) -> {
            if ("login".equals(message.path("command").asString())) {
                TlsWebSocketServer.send(session, LOGGED_IN);
            } else {
                session.close(1001, "draining", org.eclipse.jetty.websocket.api.Callback.NOOP);
            }
        })) {
            final Connection connection = DriverManager.getConnection("jdbc:ddc://localhost:" + gateway.port()
                    + "/bank?sslrootcert=" + gateway.rootCert(), login());
            final Statement statement = connection.createStatement();
            assertThatThrownBy(() -> statement.execute("SELECT 1")).hasMessageStartingWith("E-JDBC-29")
                    .hasMessageContaining("1001").extracting("SQLState").isEqualTo("08006");
            assertThat(connection.isValid(1)).isFalse();
            connection.close();
        }
    }

    @Test
    void endsTheConnectionOnTheGatewaysSessionEndedEvent() throws Exception {
        try (TlsWebSocketServer gateway = new TlsWebSocketServer((message, session) -> {
            TlsWebSocketServer.send(session, LOGGED_IN);
            TlsWebSocketServer.send(session, "{\"event\":\"sessionEnded\",\"exception\":{\"text\":\"shutting down\"}}");
        })) {
            final ConnectionSettings settings = ConnectionSettings.parse("jdbc:ddc://localhost:" + gateway.port()
                    + "/bank?sslrootcert=" + gateway.rootCert(), login());
            final WebSocketTransport transport = WebSocketTransport.connect(settings, settings.first());
            transport.send(Json.command("login")).get(5, TimeUnit.SECONDS);
            org.awaitility.Awaitility.await().atMost(java.time.Duration.ofSeconds(5)).until(() -> !transport.isOpen());
            assertThatThrownBy(() -> transport.send(Json.command("getAttributes")).get(5, TimeUnit.SECONDS))
                    .hasRootCauseMessage("shutting down");
            transport.close();
        }
    }

    // [utest -> dsn~jdbc-driver-reconnects-only-between-statements~1]
    @Test
    void failsAWaitingCommandWhenTheGatewayEndsTheSessionInsteadOfAnsweringIt() throws Exception {
        try (TlsWebSocketServer gateway = new TlsWebSocketServer((message, session) -> TlsWebSocketServer.send(
                session, "{\"status\":\"error\",\"event\":\"sessionEnded\",\"exception\":{\"text\":\"expired\"}}"))) {
            final ConnectionSettings settings = ConnectionSettings.parse("jdbc:ddc://localhost:" + gateway.port()
                    + "/bank?sslrootcert=" + gateway.rootCert(), login());
            final WebSocketTransport transport = WebSocketTransport.connect(settings, settings.first());
            assertThatThrownBy(() -> transport.send(Json.command("execute")).get(5, TimeUnit.SECONDS))
                    .isInstanceOf(ExecutionException.class).hasRootCauseMessage("expired");
            assertThat(transport.isOpen()).isFalse();
            transport.close();
        }
    }

    @Test
    void cancelsARunningStatementFromAnotherThread() throws Exception {
        final AtomicReference<Session> running = new AtomicReference<>();
        try (TlsWebSocketServer gateway = new TlsWebSocketServer((message, session) -> {
            switch (message.path("command").asString()) {
            case "login" -> TlsWebSocketServer.send(session, LOGGED_IN);
            case "execute" -> running.set(session);
            case "cancel" -> {
                TlsWebSocketServer.send(session, "{\"status\":\"error\",\"exception\":{\"sqlState\":\"57014\","
                        + "\"text\":\"ERROR: canceling statement due to user request\"}}");
                TlsWebSocketServer.send(session, OK);
            }
            default -> TlsWebSocketServer.send(session, OK);
            }
        })) {
            try (Connection connection = DriverManager.getConnection("jdbc:ddc://localhost:" + gateway.port()
                    + "/bank?sslrootcert=" + gateway.rootCert(), login())) {
                final Statement statement = connection.createStatement();
                final CompletableFuture<Void> canceller = CompletableFuture.runAsync(() -> {
                    org.awaitility.Awaitility.await().atMost(java.time.Duration.ofSeconds(5))
                            .until(() -> running.get() != null);
                    try {
                        statement.cancel();
                    } catch (final SQLException exception) {
                        throw new IllegalStateException(exception);
                    }
                });
                assertThatThrownBy(() -> statement.execute("SELECT pg_sleep(60)")).isInstanceOf(SQLException.class)
                        .extracting("SQLState").isEqualTo("57014");
                canceller.get(5, TimeUnit.SECONDS);
            }
            assertThat(gateway.received()).extracting(message -> message.path("command").asString())
                    .containsSubsequence(List.of("execute", "cancel"));
        }
    }

    @Test
    void cancelsAStatementThatRunsLongerThanItsQueryTimeout() throws Exception {
        try (TlsWebSocketServer gateway = new TlsWebSocketServer((message, session) -> {
            switch (message.path("command").asString()) {
            case "login" -> TlsWebSocketServer.send(session, LOGGED_IN);
            case "execute" -> {
                // the statement runs until the driver cancels it
            }
            case "cancel" -> {
                TlsWebSocketServer.send(session, "{\"status\":\"error\",\"exception\":{\"sqlState\":\"57014\","
                        + "\"text\":\"ERROR: canceling statement due to user request\"}}");
                TlsWebSocketServer.send(session, OK);
            }
            default -> TlsWebSocketServer.send(session, OK);
            }
        })) {
            try (Connection connection = DriverManager.getConnection("jdbc:ddc://localhost:" + gateway.port()
                    + "/bank?sslrootcert=" + gateway.rootCert(), login())) {
                final Statement statement = connection.createStatement();
                statement.setQueryTimeout(1);
                assertThatThrownBy(() -> statement.execute("SELECT pg_sleep(60)")).isInstanceOf(SQLException.class)
                        .extracting("SQLState").isEqualTo("57014");
            }
        }
    }

    @Test
    void failsTheWaitingCommandsOnAMalformedAnswerAnErrorAndAClose() {
        final WebSocketTransport.Answers malformed = new WebSocketTransport.Answers();
        final CompletableFuture<JsonNode> first = malformed.expect();
        malformed.onText(new IdleSocket(), "not json", true);
        assertThat(first).isCompletedExceptionally();
        final WebSocketTransport.Answers failed = new WebSocketTransport.Answers();
        final CompletableFuture<JsonNode> second = failed.expect();
        failed.onError(null, new java.io.IOException("reset"));
        assertThatThrownBy(second::join).hasRootCauseMessage("reset");
        final WebSocketTransport.Answers closed = new WebSocketTransport.Answers();
        final CompletableFuture<JsonNode> third = closed.expect();
        closed.onClose(null, 1001, "draining");
        assertThatThrownBy(third::join).hasRootCauseMessage("The gateway closed the connection with the status 1001 and "
                + "the reason draining.");
        assertThat(closed.expect()).isCompletedExceptionally();
    }

    @Test
    void namesAnUnknownHostInsteadOfAnEmptyCause() throws SQLException {
        final ConnectionSettings settings = ConnectionSettings.parse(
                "jdbc:ddc://nowhere.invalid:443/bank?login=token", login());
        assertThatThrownBy(() -> WebSocketTransport.connect(settings, settings.first()))
                .hasMessageStartingWith("E-JDBC-4").hasMessageContaining("nowhere.invalid:443: the host name cannot be "
                        + "resolved.");
    }

    @Test
    void failsACommandThatCouldNotBeSentAsNotSent() {
        final WebSocketTransport failing = new WebSocketTransport(new IdleSocket() {
            @Override
            public CompletableFuture<java.net.http.WebSocket> sendText(final CharSequence data, final boolean last) {
                return CompletableFuture.failedFuture(new java.io.IOException("Output closed"));
            }
        }, new WebSocketTransport.Answers());
        assertThatThrownBy(() -> failing.send(Json.command("execute")).join()).hasCauseInstanceOf(NotSent.class)
                .hasRootCauseMessage("Output closed");
    }

    @Test
    void failsACommandWhoseSendingWasInterruptedAsNotSent() {
        final WebSocketTransport waiting = new WebSocketTransport(new IdleSocket() {
            @Override
            public CompletableFuture<java.net.http.WebSocket> sendText(final CharSequence data, final boolean last) {
                return new CompletableFuture<>();
            }
        }, new WebSocketTransport.Answers());
        Thread.currentThread().interrupt();
        final CompletableFuture<JsonNode> answer = waiting.send(Json.command("execute"));
        assertThat(Thread.interrupted()).isTrue();
        assertThatThrownBy(answer::join).hasCauseInstanceOf(NotSent.class);
    }

    /** A socket that only takes the listener's requests for the next message. */
    private static class IdleSocket implements java.net.http.WebSocket {
        @Override
        public CompletableFuture<java.net.http.WebSocket> sendText(final CharSequence data, final boolean last) {
            return CompletableFuture.completedFuture(this);
        }

        @Override
        public CompletableFuture<java.net.http.WebSocket> sendBinary(final java.nio.ByteBuffer data,
                final boolean last) {
            return CompletableFuture.completedFuture(this);
        }

        @Override
        public CompletableFuture<java.net.http.WebSocket> sendPing(final java.nio.ByteBuffer message) {
            return CompletableFuture.completedFuture(this);
        }

        @Override
        public CompletableFuture<java.net.http.WebSocket> sendPong(final java.nio.ByteBuffer message) {
            return CompletableFuture.completedFuture(this);
        }

        @Override
        public CompletableFuture<java.net.http.WebSocket> sendClose(final int statusCode, final String reason) {
            return CompletableFuture.completedFuture(this);
        }

        @Override
        public void request(final long n) {
            // The next message is welcome.
        }

        @Override
        public String getSubprotocol() {
            return "";
        }

        @Override
        public boolean isOutputClosed() {
            return false;
        }

        @Override
        public boolean isInputClosed() {
            return false;
        }

        @Override
        public void abort() {
            // Nothing to end.
        }
    }

    @Test
    void namesNoReasonWhenTheGatewayClosesWithoutOne() {
        final WebSocketTransport.Answers withNull = new WebSocketTransport.Answers();
        final CompletableFuture<JsonNode> first = withNull.expect();
        withNull.onClose(null, 1000, null);
        assertThatThrownBy(first::join).hasRootCauseMessage("The gateway closed the connection with the status 1000.");
        final WebSocketTransport.Answers withEmpty = new WebSocketTransport.Answers();
        final CompletableFuture<JsonNode> second = withEmpty.expect();
        withEmpty.onClose(null, 1000, "");
        assertThatThrownBy(second::join).hasRootCauseMessage("The gateway closed the connection with the status 1000.");
    }
}
