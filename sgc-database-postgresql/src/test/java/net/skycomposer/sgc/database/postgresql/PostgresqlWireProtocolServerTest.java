package net.skycomposer.sgc.database.postgresql;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.ByteArrayOutputStream;
import java.io.DataInputStream;
import java.io.IOException;
import java.io.OutputStream;
import java.net.InetAddress;
import java.net.ServerSocket;
import java.net.Socket;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.Executor;
import java.util.concurrent.Executors;

import javax.net.ssl.SSLContext;
import javax.net.ssl.SSLParameters;
import javax.net.ssl.SSLSocket;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import net.skycomposer.sgc.database.spi.ClientSessionAccess;
import net.skycomposer.sgc.database.spi.ClientStatement;
import net.skycomposer.sgc.database.spi.ClientStatements;
import net.skycomposer.sgc.database.spi.ClientSessionFacts;
import net.skycomposer.sgc.database.spi.GatewayAnswer;
import net.skycomposer.sgc.database.spi.LoginKind;
import net.skycomposer.sgc.database.spi.ProtocolSession;
import net.skycomposer.sgc.database.spi.ReferenceEndpoint;
import net.skycomposer.sgc.database.spi.SessionLease;
import net.skycomposer.sgc.database.spi.SessionRole;
import net.skycomposer.sgc.database.spi.SessionSearchPath;
import net.skycomposer.sgc.database.spi.TokenAdmission;
import net.skycomposer.sgc.identity.spi.AccessToken;

/**
 * The PostgreSQL relay between a raw protocol client and a scripted reference database: TLS on both sides, the
 * forwarded login, the session's schema, and the gateway's refusals in their place among the database's answers.
 */
class PostgresqlWireProtocolServerTest {
    private static final String MIXED = "E 0A000 E-PG-7: A gateway statement and a database statement";
    private static final String ASYNC = "/* sgc: async */ INSERT INTO buffered.transfer";
    private final List<String> routed = new CopyOnWriteArrayList<>();
    private final List<String> roles = new CopyOnWriteArrayList<>();
    private final List<String> transactions = new CopyOnWriteArrayList<>();
    private final List<String> notices = new CopyOnWriteArrayList<>();
    private FakeReferenceDatabase database;
    private ServerSocket gateway;
    private String referenceHost = "localhost";
    private boolean routingFails;
    private final GatewayStatements gatewayStatements = new GatewayStatements();
    private TokenAdmission tokenAdmission = new TokenAdmission.Refused("E-SPI-1: no token logins");
    private final List<String> tokenLogins = new CopyOnWriteArrayList<>();
    private SessionLease lease = SessionLease.unbounded();
    private final List<String> loginsEnded = new CopyOnWriteArrayList<>();

    @BeforeEach
    void start() throws IOException {
        this.database = new FakeReferenceDatabase();
        this.gateway = new ServerSocket(0, 50, InetAddress.getLoopbackAddress());
        final PostgresqlWireProtocolServer server = new PostgresqlWireProtocolServer();
        assertThat(server.name()).isEqualTo("postgresql");
        assertThat(server.applicationProtocols()).containsExactly("postgresql");
        Thread.ofVirtual().start(() -> {
            while (!this.gateway.isClosed()) {
                try {
                    final Socket client = this.gateway.accept();
                    Thread.ofVirtual().start(() -> {
                        try (client) {
                            SocketConnector.serve(server, client, TestTls.server(), new Session());
                        } catch (final IOException _) {
                            // the test's client closed
                        }
                    });
                } catch (final IOException _) {
                    return;
                }
            }
        });
    }

    @AfterEach
    void stop() throws IOException {
        this.gateway.close();
        this.database.close();
    }

    // [utest -> dsn~wire-protocol-through-plugin~1]
    // [utest -> dsn~forwarded-client-login~1]
    // [utest -> dsn~database-certificate-at-the-gateway~1]
    @Test
    void forwardsTheLoginAndPassesAQueryThroughUnchanged() throws IOException {
        try (Client client = Client.connect(port(), "bank", "secret")) {
            assertThat(client.login()).containsSubsequence("R", "R", "R", "R", "S", "K", "Z");
            assertThat(client.query("SELECT 42")).containsExactly("C", "Z");
        }
        assertThat(this.database.database()).isEqualTo("real_bank");
        assertThat(this.database.received()).containsSubsequence("p first", "p final",
                "Q " + PostgresqlSessionRelay.CURRENT_SCHEMA, "Q SELECT 42");
        assertThat(this.routed).contains("SELECT 42 @ public on bank");
        assertLoginsEnded("PASSWORD true");
    }

    // [utest -> dsn~wire-protocol-through-plugin~1]
    @Test
    void answersARefusedQueryWithItsErrorJustBeforeTheReadyForQuery() throws IOException {
        try (Client client = Client.connect(port(), "bank", "secret")) {
            client.login();
            assertThat(client.query("INSERT INTO transfers.transfer VALUES (1)")).containsExactly("E 0A000 E-SGC-20: no",
                    "Z");
            assertThat(client.query("SELECT 1")).containsExactly("C", "Z");
        }
        assertThat(this.database.received()).noneMatch(message -> message.contains("INSERT"))
                .contains("S ");
    }

    // [utest -> dsn~wire-protocol-through-plugin~1]
    @Test
    void routesTheNextStatementByTheSearchPathTheClientSet() throws IOException {
        try (Client client = Client.connect(port(), "bank", "secret")) {
            client.login();
            assertThat(client.query("SET search_path TO transfers")).containsExactly("C", "Z");
            assertThat(client.query("SELECT 1")).containsExactly("C", "Z");
        }
        assertThat(this.routed).contains("SELECT 1 @ transfers on bank");
    }

    // [utest -> dsn~grant-snapshot-as-events~1]
    @Test
    void decidesEachStatementByTheRoleTheSessionRunsAs() throws IOException {
        try (Client client = Client.connect(port(), "bank", "secret")) {
            client.login();
            client.query("SELECT 1");
            assertThat(client.query("SET ROLE transfer_writers")).containsExactly("C", "Z");
            client.query("SELECT 2");
            assertThat(client.query("RESET ROLE")).containsExactly("C", "Z");
            client.query("SELECT 3");
        }
        assertThat(this.roles).contains("SELECT 1 as " + SessionRole.of("teller"),
                "SELECT 2 as " + new SessionRole("teller", true), "SELECT 3 as " + SessionRole.of("teller"));
    }

    // [utest -> dsn~grant-snapshot-as-events~1]
    @Test
    void asksForTheRoleAgainWhenATransactionThatChangedItEnds() throws IOException {
        try (Client client = Client.connect(port(), "bank", "secret")) {
            client.login();
            client.query("BEGIN");
            client.query("SET ROLE transfer_writers");
            client.query("RESET ROLE");
            client.query("ROLLBACK");
            client.query("SELECT 1");
        }
        assertThat(this.database.received().stream()
                .filter(message -> message.equals("Q " + PostgresqlSessionRelay.CURRENT_SCHEMA))).hasSize(4);
        assertThat(this.roles).contains("SELECT 1 as " + SessionRole.of("teller"));
    }

    // [utest -> dsn~grant-snapshot-as-events~1]
    @Test
    void takesTheRoleAsChangedWhenTheDatabaseCannotTellIt() throws IOException {
        try (Client client = Client.connect(port(), "bank", "secret")) {
            client.login();
            this.database.failFacts();
            client.query("RESET ROLE");
            client.query("SELECT 1");
        }
        assertThat(this.roles).contains("SELECT 1 as " + new SessionRole("teller", true));
    }

    // [utest -> dsn~wire-protocol-through-plugin~1]
    @Test
    void dropsTheRestOfARefusedExtendedQueryUntilItsSync() throws IOException {
        try (Client client = Client.connect(port(), "bank", "secret")) {
            client.login();
            client.send('P', text("", "INSERT INTO transfers.transfer VALUES (1)"), new byte[] { 0, 0 });
            client.send('B', new byte[] { 0, 0, 0, 0, 0, 0, 0, 0, 0, 0 });
            client.send('E', new byte[] { 0, 0, 0, 0, 0 });
            client.send('S');
            assertThat(client.answersUntilReady()).containsExactly("E 0A000 E-SGC-20: no", "Z");
            client.send('P', text("", "SELECT 1"), new byte[] { 0, 0 });
            client.send('S');
            assertThat(client.answersUntilReady()).containsExactly("1", "Z");
        }
        assertThat(this.database.received()).noneMatch(message -> message.contains("INSERT"));
    }

    // [utest -> dsn~wire-protocol-through-plugin~1]
    @Test
    void takesTheTransactionABeginSentBeforeTheSameSyncOpensAndTheEndOfIt() throws IOException {
        try (Client client = Client.connect(port(), "bank", "secret")) {
            client.login();
            client.send('P', text("", "BEGIN"), new byte[] { 0, 0 });
            client.send('P', text("", "SET LOCAL sgc.write_mode = 'async'"), new byte[] { 0, 0 });
            client.send('P', text("", "/* end */ COMMIT"), new byte[] { 0, 0 });
            client.send('P', text("", "SELECT 2"), new byte[] { 0, 0 });
            client.send('P', text("", "START TRANSACTION"), new byte[] { 0, 0 });
            client.send('P', text("", "ROLLBACK TO SAVEPOINT s"), new byte[] { 0, 0 });
            client.send('S');
            assertThat(client.answersUntilReady()).containsExactly("1", "1", "1", "1", "1", "1", "Z");
            assertThat(client.query("SELECT 1")).containsExactly("C", "Z");
        }
        assertThat(this.transactions).containsSubsequence("SET LOCAL sgc.write_mode = 'async': OPEN",
                "/* end */ COMMIT: OPEN", "SELECT 2: NONE", "ROLLBACK TO SAVEPOINT s: OPEN", "SELECT 1: NONE");
    }

    // [utest -> dsn~buffered-asynchronous-writes~1]
    @Test
    void sendsTheGatewaysWarningsForTheSessionBeforeTheAnswersReadyForQuery() throws IOException {
        try (Client client = Client.connect(port(), "bank", "secret")) {
            client.login();
            this.notices.add("W-SGC-97: a dead letter");
            assertThat(client.query("SELECT 1")).containsExactly("C", "N 01000 W-SGC-97: a dead letter", "Z");
            this.notices.add("W-SGC-97: another");
            assertThat(client.query("SHOW GATEWAY SCHEMAS")).contains("N 01000 W-SGC-97: another").endsWith("Z");
            assertThat(client.query("SELECT 1")).containsExactly("C", "Z");
        }
    }

    @Test
    void routesTheNextStatementByASearchPathSetInTheExtendedProtocol() throws IOException {
        try (Client client = Client.connect(port(), "bank", "secret")) {
            client.login();
            client.send('P', text("", "SET search_path TO transfers"), new byte[] { 0, 0 });
            client.send('S');
            assertThat(client.answersUntilReady()).containsExactly("1", "Z");
            assertThat(client.query("SELECT 1")).containsExactly("C", "Z");
        }
        assertThat(this.routed).contains("SELECT 1 @ transfers on bank");
    }

    @Test
    void passesTheDatabasesErrorsAndFunctionCallsOn() throws IOException {
        try (Client client = Client.connect(port(), "bank", "secret")) {
            client.login();
            assertThat(client.query(FakeReferenceDatabase.FAILING_QUERY)).containsExactly("E 22012 division by zero",
                    "Z");
            client.send('F', new byte[] { 0, 0, 0, 1, 0, 0, 0, 0, 0, 0 });
            assertThat(client.answersUntilReady()).containsExactly("V", "Z");
        }
    }

    @Test
    void endsTheSessionWhenTheClientTerminates() throws IOException {
        try (Client client = Client.connect(port(), "bank", "secret")) {
            client.login();
            client.send('X');
            assertThat(client.input.read()).isEqualTo(-1);
        }
        assertThat(this.database.received()).anyMatch(message -> message.startsWith("X"));
    }

    // [utest -> dsn~forwarded-client-login~1]
    @Test
    void passesTheDatabasesAnswerToAWrongPasswordOn() throws IOException {
        try (Client client = Client.connect(port(), "bank", FakeReferenceDatabase.WRONG_PASSWORD)) {
            assertThat(client.login()).contains("E 28P01 password authentication failed for user \"teller\"");
        }
    }

    // [utest -> dsn~forwarded-client-login~1]
    // [utest -> dsn~gateway-ends-token-sessions~1]
    @Test
    void sendsAnAdmittedTokenAsOauthbearerAndEndsTheSessionWhenTheGatewaySays() throws IOException {
        this.database.letLogInWithTokens();
        final CompletableFuture<String> sessionEnd = new CompletableFuture<>();
        this.tokenAdmission = new TokenAdmission.Admitted(AccessToken.of("valid"), sessionEnd, () -> this.tokenLogins.add("refused"));
        try (Client client = Client.connect(port(), "bank", "the-clients-token")) {
            assertThat(client.login()).containsSubsequence("R", "R", "S", "K", "Z");
            assertThat(client.query("SELECT 1")).containsExactly("C", "Z");
            sessionEnd.complete("E-SGC-35: The access token of role teller expired");
            assertThat(client.answersUntilEnd()).contains("E 08006 E-SGC-35: The access token of role teller expired");
        }
        assertThat(this.tokenLogins).containsExactly("teller the-clients-token");
        assertLoginsEnded("TOKEN true");
        assertThat(this.database.received()).contains("p bearer valid");
    }

    // [utest -> dsn~forwarded-client-login~1]
    @Test
    void refusesATokenLoginTheGatewayRefusesBeforeTheDatabaseSeesIt() throws IOException {
        this.database.letLogInWithTokens();
        this.tokenAdmission = new TokenAdmission.Refused("E-SGC-34: refused");
        try (Client client = Client.connect(port(), "bank", "expired")) {
            assertThat(client.login()).contains("E 28000 E-SGC-34: refused");
        }
        assertThat(this.database.received()).noneMatch(message -> message.startsWith("p bearer"));
        assertLoginsEnded("TOKEN false");
    }

    // [utest -> dsn~forwarded-client-login~1]
    @Test
    void answersTheDatabasesRefusalOfATokenWithItsOwnErrorAndTellsTheGateway() throws IOException {
        this.database.letLogInWithTokens();
        final CompletableFuture<String> sessionEnd = new CompletableFuture<>();
        this.tokenAdmission = new TokenAdmission.Admitted(AccessToken.of("unmapped"), sessionEnd, () -> this.tokenLogins.add("refused"));
        try (Client client = Client.connect(port(), "bank", "unmapped")) {
            assertThat(client.login()).anySatisfy(answer -> assertThat(answer)
                    .startsWith("E 28000 E-PG-8: PostgreSQL refused the token.").contains("pg_ident.conf"));
        }
        assertThat(this.database.received()).contains("p bearer unmapped", "p 1");
        assertThat(this.tokenLogins).contains("refused");
        assertThat(sessionEnd).isCancelled();
        assertLoginsEnded("TOKEN false");
    }

    // [utest -> dsn~postgresql-protocol-entry-point~1]
    @Test
    void refusesASessionTheGatewayDoesNotLeaseBeforeItConnectsToTheDatabase() throws IOException {
        final RecordingLease refused = new RecordingLease(
                Optional.of(new GatewayAnswer.Refused("53300", "E-SGC-41: full")));
        this.lease = refused;
        try (Client client = Client.connect(port(), "bank", "secret")) {
            assertThat(client.startupAnswer()).isEqualTo("E 53300 E-SGC-41: full");
        }
        assertThat(this.database.received()).isEmpty();
        assertThat(refused.closed).isDone();
    }

    // [utest -> dsn~postgresql-protocol-entry-point~1]
    @Test
    void tellsTheLeaseTheTransactionStatusAndEndsTheSessionWhenTheLeaseEndsIt() throws IOException {
        final RecordingLease leased = new RecordingLease(Optional.empty());
        this.lease = leased;
        try (Client client = Client.connect(port(), "bank", "secret")) {
            assertThat(client.login()).contains("Z");
            client.query("BEGIN");
            client.query("SELECT 1");
            assertThat(leased.states).containsExactly(true);
            client.query("COMMIT");
            // the relay tells the lease right after the client has its ReadyForQuery
            assertThat(leased.idle).succeedsWithin(Duration.ofSeconds(5));
            assertThat(leased.states).containsExactly(true, false);
            leased.end.complete(new GatewayAnswer.Refused("57P01", "E-SGC-42: shutting down"));
            assertThat(client.answersUntilEnd()).contains("E 57P01 E-SGC-42: shutting down");
        }
        assertThat(leased.closed).succeedsWithin(Duration.ofSeconds(5));
    }

    // [utest -> dsn~database-certificate-at-the-gateway~1]
    @Test
    void refusesAReferenceWhoseCertificateDoesNotNameItsHost() throws IOException {
        this.referenceHost = "127.0.0.2";
        try (Client client = Client.connect(port(), "bank", "secret")) {
            assertThat(client.startupAnswer()).startsWith("E 08006 E-PG-2: The certificate of reference 'bank'");
        }
    }

    @Test
    void refusesADatabaseThatNoReferenceServes() throws IOException {
        try (Client client = Client.connect(port(), "unknown", "secret")) {
            assertThat(client.startupAnswer()).isEqualTo("E 08006 E-SGC-23: no reference");
        }
    }

    @Test
    void refusesAReferenceThatCannotBeReached() throws IOException {
        this.database.close();
        try (Client client = Client.connect(port(), "bank", "secret")) {
            assertThat(client.startupAnswer()).startsWith("E 08006 E-PG-3: The reference 'bank' cannot be reached");
        }
    }

    @Test
    void refusesAStatementWhoseRouteCannotBeDecided() throws IOException {
        try (Client client = Client.connect(port(), "bank", "secret")) {
            client.login();
            this.routingFails = true;
            assertThat(client.query("SELECT 1")).hasSize(2).first().asString()
                    .startsWith("E 0A000 E-PG-5: The gateway cannot decide the route of the statement");
        }
    }

    @Test
    void refusesAnUnencryptedLogin() throws IOException {
        try (Socket socket = new Socket(InetAddress.getLoopbackAddress(), port())) {
            socket.getOutputStream().write(ByteBuffer.allocate(8).putInt(8).putInt(PostgresqlWireProtocolServer.PROTOCOL_3)
                    .array());
            final PostgresqlMessage answer = PostgresqlMessage.read(new DataInputStream(socket.getInputStream()));
            assertThat(new String(answer.body(), StandardCharsets.UTF_8)).contains("E-PG-4");
        }
    }

    @Test
    void sendsAnUnencryptedCancelRequestToEveryReference() throws IOException {
        try (Socket socket = new Socket(InetAddress.getLoopbackAddress(), port())) {
            socket.getOutputStream().write(ByteBuffer.allocate(16).putInt(16)
                    .putInt(PostgresqlWireProtocolServer.CANCEL_REQUEST).putInt(42).putInt(7).array());
            assertThat(socket.getInputStream().read()).isEqualTo(-1);
        }
        assertThat(this.database.received()).contains("CANCEL");
    }

    @Test
    void refusesGssEncryptionAndAcceptsTlsAfterwards() throws IOException {
        try (Socket socket = new Socket(InetAddress.getLoopbackAddress(), port())) {
            socket.getOutputStream().write(ByteBuffer.allocate(8).putInt(8)
                    .putInt(PostgresqlWireProtocolServer.GSSENC_REQUEST).array());
            assertThat(socket.getInputStream().read()).isEqualTo('N');
            try (Client client = Client.overTls(socket, true, "bank", "secret")) {
                assertThat(client.login()).contains("Z");
            }
        }
    }

    @Test
    void acceptsDirectTlsWithTheApplicationProtocolPostgresql() throws IOException {
        try (Client client = Client.overTls(new Socket(InetAddress.getLoopbackAddress(), port()), false, "bank",
                "secret")) {
            assertThat(client.login()).contains("Z");
            assertThat(client.query("SELECT 1")).containsExactly("C", "Z");
        }
    }

    private int port() {
        return this.gateway.getLocalPort();
    }

    // [utest -> dsn~antlr-grammar-for-extension-statements~1]
    @Test
    void answersAGatewayStatementOfASimpleQueryWithoutTheDatabase() throws IOException {
        try (Client client = Client.connect(port(), "bank", "secret")) {
            client.login();
            assertThat(client.query("SHOW GATEWAY SCHEMAS")).containsExactly("T", "D accounts", "C", "Z");
            assertThat(client.query("SELECT 1")).containsExactly("C", "Z");
        }
        assertThat(this.database.received()).noneMatch(message -> message.contains("GATEWAY")).contains("S ");
    }

    // [utest -> dsn~schemas-declared-only-with-sql~1]
    @Test
    void asksTheClientsOwnSessionWhichSchemasItsRoleMayUse() throws IOException {
        try (Client client = Client.connect(port(), "bank", "secret")) {
            client.login();
            assertThat(client.query("SHOW GATEWAY SCHEMAS")).containsExactly("T", "D accounts", "C", "Z");
        }
        assertThat(this.database.received()).anyMatch(message -> message.startsWith("Q SELECT current_user, ")
                && message.contains("E'accounts'") && message.contains("E'ledger'")
                && message.contains("has_schema_privilege(n.oid, 'USAGE')"));
    }

    // [utest -> dsn~schemas-declared-only-with-sql~1]
    @Test
    void answersInsideATransactionWithTheSessionsOwnStatus() throws IOException {
        try (Client client = Client.connect(port(), "bank", "secret")) {
            client.login();
            assertThat(client.query("BEGIN")).containsExactly("C", "Z T");
            assertThat(client.query("SHOW GATEWAY SCHEMAS")).containsExactly("E 25001 in a transaction",
                    "Z T");
            assertThat(client.query("COMMIT")).containsExactly("C", "Z");
        }
        assertThat(this.database.received()).noneMatch(message -> message.startsWith("Q SELECT current_user"));
    }

    // [utest -> dsn~antlr-grammar-for-extension-statements~1]
    @Test
    void answersAGatewayStatementOfTheExtendedProtocolMessageByMessage() throws IOException {
        try (Client client = Client.connect(port(), "bank", "secret")) {
            client.login();
            client.send('P', text("", "SHOW GATEWAY SCHEMAS"), new byte[] { 0, 0 });
            client.send('B', new byte[] { 0, 0, 0, 0, 0, 0, 0, 0, 0, 0 });
            client.send('D', text("P"), new byte[] { 0 });
            client.send('E', new byte[] { 0, 0, 0, 0, 0 });
            client.send('H');
            client.send('S');
            assertThat(client.answersUntilReady()).containsExactly("1", "2", "T", "D accounts", "C", "Z");
        }
        assertThat(this.database.received()).noneMatch(message -> message.contains("GATEWAY"));
    }

    // [utest -> dsn~antlr-grammar-for-extension-statements~1]
    @Test
    void answersANamedGatewayStatementPreparedBeforeItsExecution() throws IOException {
        try (Client client = Client.connect(port(), "bank", "secret")) {
            client.login();
            client.send('P', text("s1", "CREATE GATEWAY SCHEMA accounts"), new byte[] { 0, 0 });
            client.send('D', text("Ss1"));
            client.send('S');
            assertThat(client.answersUntilReady()).containsExactly("1", "t", "n", "Z");
            client.send('B', text("", "s1"), new byte[] { 0, 0, 0, 0, 0, 0 });
            client.send('E', new byte[] { 0, 0, 0, 0, 0 });
            client.send('C', text("Ss1"));
            client.send('S');
            assertThat(client.answersUntilReady()).containsExactly("2", "C", "3", "Z");
            client.send('B', text("", "s1"), new byte[] { 0, 0, 0, 0, 0, 0 });
            client.send('S');
            assertThat(client.answersUntilReady()).containsExactly("2", "Z");
        }
    }

    // [utest -> dsn~antlr-grammar-for-extension-statements~1]
    @Test
    void skipsTheRestOfAnExtendedGatewayStatementAfterItsRefusal() throws IOException {
        try (Client client = Client.connect(port(), "bank", "secret")) {
            client.login();
            client.send('P', text("", "CREATE GATEWAY SCHEMA ledger"), new byte[] { 0, 0 });
            client.send('B', new byte[] { 0, 0, 0, 0, 0, 0, 0, 0, 0, 0 });
            client.send('E', new byte[] { 0, 0, 0, 0, 0 });
            client.send('C', text("S"));
            client.send('S');
            assertThat(client.answersUntilReady()).containsExactly("1", "2", "E 42501 not yours", "Z");
        }
    }

    // [utest -> dsn~antlr-grammar-for-extension-statements~1]
    @Test
    void refusesAGatewayStatementBetweenTheSameSyncsAsADatabaseStatement() throws IOException {
        try (Client client = Client.connect(port(), "bank", "secret")) {
            client.login();
            client.send('P', text("", "SELECT 1"), new byte[] { 0, 0 });
            client.send('P', text("g", "SHOW GATEWAY SCHEMAS"), new byte[] { 0, 0 });
            client.send('S');
            assertThat(client.answersUntilReady()).satisfiesExactly(first -> assertThat(first).isEqualTo("1"),
                    error -> assertThat(error).startsWith(MIXED), ready -> assertThat(ready).isEqualTo("Z"));
            client.send('P', text("g", "SHOW GATEWAY SCHEMAS"), new byte[] { 0, 0 });
            client.send('P', text("", "SELECT 1"), new byte[] { 0, 0 });
            client.send('S');
            assertThat(client.answersUntilReady()).satisfiesExactly(error -> assertThat(error).startsWith(MIXED),
                    ready -> assertThat(ready).isEqualTo("Z"));
        }
    }

    // [utest -> dsn~buffered-asynchronous-writes~1]
    @Test
    void answersADeferredWriteOfASimpleQueryWithoutTheDatabase() throws IOException {
        try (Client client = Client.connect(port(), "bank", "secret")) {
            client.login();
            assertThat(client.query(ASYNC + " VALUES (7)")).containsExactly("N 01000 W-SGC-96: taken []", "C", "Z");
        }
        assertThat(this.database.received()).noneMatch(message -> message.contains("buffered")).contains("S ");
    }

    // [utest -> dsn~write-mode-chosen-per-transaction~1]
    @Test
    void holdsTheAsynchronousWritesOfATransactionAndEndsItWhenTheGatewayTookThem() throws IOException {
        try (Client client = Client.connect(port(), "bank", "secret")) {
            client.login();
            assertThat(client.query("BEGIN")).containsExactly("C", "Z T");
            assertThat(client.query(ASYNC + " VALUES (8)")).containsExactly("C", "Z T");
            assertThat(client.query(ASYNC + " VALUES (9)")).containsExactly("C", "Z T");
            assertThat(client.query("COMMIT")).containsExactly("N 01000 W-SGC-96: committed [[], []]", "C", "Z");
            assertThat(client.query("BEGIN")).containsExactly("C", "Z T");
            client.send('P', text("", ASYNC + " VALUES ($1)"), new byte[] { 0, 0 });
            client.send('B', text("", ""), new byte[] { 0, 0, 0, 1, 0, 0, 0, 4, 'l', 'o', 's', 't', 0, 0 });
            client.send('E', new byte[] { 0, 0, 0, 0, 0 });
            client.send('S');
            assertThat(client.answersUntilReady()).containsExactly("1", "2", "C", "Z T");
            assertThat(client.query("COMMIT")).containsExactly("E 58000 E-SGC-105: lost", "Z");
            assertThat(client.query("SELECT 1")).containsExactly("C", "Z");
        }
        assertThat(this.database.received()).noneMatch(message -> message.contains("buffered"))
                .contains("Q COMMIT", "Q ROLLBACK");
    }

    // [utest -> dsn~buffered-asynchronous-writes~1]
    @Test
    void decidesANamedStatementAgainAtEachBindSoThatACommitPreparedBeforeEndsTheHeldWrites() throws IOException {
        try (Client client = Client.connect(port(), "bank", "secret")) {
            client.login();
            assertThat(client.query("BEGIN")).containsExactly("C", "Z T");
            client.send('P', text("commit", "COMMIT"), new byte[] { 0, 0 });
            client.send('B', text("", "commit"), new byte[] { 0, 0, 0, 0, 0, 0 });
            client.send('E', new byte[] { 0, 0, 0, 0, 0 });
            client.send('S');
            assertThat(client.answersUntilReady()).startsWith("1", "2", "C");
            assertThat(client.query("BEGIN")).containsExactly("C", "Z T");
            assertThat(client.query(ASYNC + " VALUES (10)")).containsExactly("C", "Z T");
            client.send('B', text("", "commit"), new byte[] { 0, 0, 0, 0, 0, 0 });
            client.send('E', new byte[] { 0, 0, 0, 0, 0 });
            client.send('S');
            assertThat(client.answersUntilReady())
                    .containsExactly("2", "N 01000 W-SGC-96: committed [[]]", "C", "Z");
        }
        assertThat(this.database.received()).contains("Q COMMIT");
    }

    @Test
    void refusesABindOfANamedStatementWhoseDecisionIsNowARefusal() throws IOException {
        try (Client client = Client.connect(port(), "bank", "secret")) {
            client.login();
            client.send('P', text("three", "SELECT 3"), new byte[] { 0, 0 });
            client.send('S');
            assertThat(client.answersUntilReady()).containsExactly("1", "Z");
            this.routingFails = true;
            client.send('B', text("", "three"), new byte[] { 0, 0, 0, 0, 0, 0 });
            client.send('E', new byte[] { 0, 0, 0, 0, 0 });
            client.send('S');
            assertThat(client.answersUntilReady()).satisfiesExactly(
                    error -> assertThat(error).startsWith("E 0A000 E-PG-5"), ready -> assertThat(ready).isEqualTo("Z"));
        }
    }

    @Test
    void refusesABindThatTheGatewayAnswersAfterADatabaseStatementBeforeTheSameSync() throws IOException {
        try (Client client = Client.connect(port(), "bank", "secret")) {
            client.login();
            assertThat(client.query("BEGIN")).containsExactly("C", "Z T");
            client.send('P', text("commit", "COMMIT"), new byte[] { 0, 0 });
            client.send('S');
            client.answersUntilReady();
            assertThat(client.query(ASYNC + " VALUES (11)")).containsExactly("C", "Z T");
            client.send('P', text("", "SELECT 1"), new byte[] { 0, 0 });
            client.send('B', text("p", "commit"), new byte[] { 0, 0, 0, 0, 0, 0 });
            client.send('E', text("p"), new byte[] { 0, 0, 0, 0 });
            client.send('S');
            assertThat(client.answersUntilReady()).anySatisfy(
                    error -> assertThat(error).startsWith("E 0A000 E-PG-7"));
        }
    }

    // [utest -> dsn~buffered-asynchronous-writes~1]
    @Test
    void answersADeferredWriteOfTheExtendedProtocolWithItsBoundValues() throws IOException {
        try (Client client = Client.connect(port(), "bank", "secret")) {
            client.login();
            client.send('P', text("w", ASYNC + " VALUES ($1, $2)"), new byte[] { 0, 1, 0, 0, 0, 23 });
            client.send('D', text("Sw"));
            client.send('B', text("", "w"), new byte[] { 0, 0, 0, 2, 0, 0, 0, 1, '7', -1, -1, -1, -1, 0, 0 });
            client.send('E', new byte[] { 0, 0, 0, 0, 0 });
            client.send('S');
            assertThat(client.answersUntilReady()).containsExactly("1", "t", "n", "2",
                    "N 01000 W-SGC-96: taken [7, null]", "C", "Z");
            client.send('B', text("", "w"), new byte[] { 0, 1, 0, 1, 0, 1, 0, 0, 0, 1, 7, 0, 0 });
            client.send('E', new byte[] { 0, 0, 0, 0, 0 });
            client.send('S');
            assertThat(client.answersUntilReady()).satisfiesExactly(bound -> assertThat(bound).isEqualTo("2"),
                    error -> assertThat(error).startsWith("E 0A000 E-PG-10: The parameter $1 of an asynchronous "
                            + "write is bound in binary format."),
                    ready -> assertThat(ready).isEqualTo("Z"));
        }
        assertThat(this.database.received()).noneMatch(message -> message.contains("buffered"));
    }

    @Test
    void readsTheParameterTypesOfAParseAndTheMarkersItLeavesOpen() {
        assertThat(new PostgresqlMessage('P', concat(text("w", "INSERT INTO t VALUES ($1, $3)"),
                new byte[] { 0, 1, 0, 0, 0, 23 })).parsedParameterTypes())
                .containsExactly(23, PostgresqlMessage.TEXT, PostgresqlMessage.TEXT);
        assertThat(PostgresqlMessage.parameterDescription(List.of(23, 25)).body())
                .containsExactly(0, 2, 0, 0, 0, 23, 0, 0, 0, 25);
    }

    private static byte[] concat(final byte[] first, final byte[] second) {
        final ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        bytes.writeBytes(first);
        bytes.writeBytes(second);
        return bytes.toByteArray();
    }

    // [utest -> dsn~antlr-grammar-for-extension-statements~1]
    @Test
    void answersAFailingGatewayWithItsOwnErrorAndKeepsTheSession() throws IOException {
        this.gatewayStatements.fails = true;
        try (Client client = Client.connect(port(), "bank", "secret")) {
            client.login();
            final List<String> answers = client.query("SHOW GATEWAY SCHEMAS");
            assertThat(answers).hasSize(2).last().isEqualTo("Z");
            assertThat(answers.getFirst()).startsWith("E 58000 E-PG-6: The gateway cannot answer its statement: "
                    + "'the configuration database is down'.");
            assertThat(client.query("SELECT 1")).containsExactly("C", "Z");
        }
    }

    /** The gateway's own statements in the tests: a listing that asks the session which schemas its role may use. */
    private static final class GatewayStatements {
        private volatile boolean fails;

        Optional<List<String>> describe(final String statement) {
            if (statement.startsWith("SHOW GATEWAY")) {
                return Optional.of(List.of("schema"));
            }
            return statement.startsWith("CREATE GATEWAY SCHEMA ") ? Optional.of(List.of()) : Optional.empty();
        }

        Optional<GatewayAnswer> answer(final String statement, final ClientSessionAccess access) {
            if (this.fails) {
                throw new IllegalStateException("the configuration database is down");
            }
            if (statement.startsWith("CREATE GATEWAY SCHEMA ")) {
                return Optional.of(statement.endsWith("accounts") ? new GatewayAnswer.Completed("CREATE GATEWAY SCHEMA")
                        : new GatewayAnswer.Refused("42501", "not yours"));
            }
            if (!statement.startsWith("SHOW GATEWAY")) {
                return Optional.empty();
            }
            final ClientSessionFacts facts = access.facts(Set.of("accounts", "ledger"));
            if (facts.inTransaction()) {
                return Optional.of(new GatewayAnswer.Refused("25001", "in a transaction"));
            }
            return Optional.of(new GatewayAnswer.Rows(List.of("schema"), facts.usable().stream().sorted()
                    .map(List::of).toList(), "SHOW"));
        }
    }

    private static byte[] text(final String... values) {
        final ByteArrayOutputStream body = new ByteArrayOutputStream();
        for (final String value : values) {
            body.writeBytes(value.getBytes(StandardCharsets.UTF_8));
            body.write(0);
        }
        return body.toByteArray();
    }

    /** Waits briefly for the plugin's report, which follows the answer the client already read. */
    private void assertLoginsEnded(final String... expected) {
        final long until = System.nanoTime() + Duration.ofSeconds(5).toNanos();
        while (this.loginsEnded.size() < expected.length && System.nanoTime() < until) {
            Thread.onSpinWait();
        }
        assertThat(this.loginsEnded).containsExactly(expected);
    }

    /** A lease that records what the plugin tells it, and that the test ends. */
    private static final class RecordingLease implements SessionLease {
        private final Optional<GatewayAnswer.Refused> refusal;
        private final CompletableFuture<GatewayAnswer.Refused> end = new CompletableFuture<>();
        private final List<Boolean> states = new CopyOnWriteArrayList<>();
        private final CompletableFuture<Void> closed = new CompletableFuture<>();
        private final CompletableFuture<Void> idle = new CompletableFuture<>();

        RecordingLease(final Optional<GatewayAnswer.Refused> refusal) {
            this.refusal = refusal;
        }

        @Override
        public Optional<GatewayAnswer.Refused> refusal() {
            return this.refusal;
        }

        @Override
        public CompletableFuture<GatewayAnswer.Refused> end() {
            return this.end;
        }

        @Override
        public void inTransaction(final boolean inTransaction) {
            this.states.add(inTransaction);
            if (!inTransaction) {
                this.idle.complete(null);
            }
        }

        @Override
        public void close() {
            this.closed.complete(null);
        }
    }

    /** The gateway's decisions in the tests: the reference {@code bank}, and refusals of writes to {@code transfers}. */
    private final class Session implements ProtocolSession {
        @Override
        public SSLContext referenceTls() {
            return TestTls.trusting();
        }

        @Override
        public Executor threads() {
            return Executors.newVirtualThreadPerTaskExecutor();
        }

        @Override
        public Duration loginTimeout() {
            return Duration.ofSeconds(5);
        }

        @Override
        public ReferenceEndpoint open(final String name) {
            if (!"bank".equals(name)) {
                throw new IllegalArgumentException("E-SGC-23: no reference");
            }
            return new ReferenceEndpoint(name, PostgresqlWireProtocolServerTest.this.referenceHost,
                    PostgresqlWireProtocolServerTest.this.database.port(), "real_" + name);
        }

        @Override
        public List<ReferenceEndpoint> references() {
            return List.of(open("bank"));
        }

        @Override
        public ClientStatements statements(final String reference) {
            final List<List<String>> held = new ArrayList<>();
            final ClientStatements decisions = (bound, searchPath, role) -> {
                if (PostgresqlWireProtocolServerTest.this.routingFails) {
                    throw new IllegalStateException("the configuration database is down");
                }
                final String statement = bound.sql();
                PostgresqlWireProtocolServerTest.this.routed.add(statement + " @ " + searchPath.schema() + " on "
                        + reference);
                PostgresqlWireProtocolServerTest.this.roles.add(statement + " as " + role);
                PostgresqlWireProtocolServerTest.this.transactions.add(statement + ": " + bound.transaction());
                if ("COMMIT".equals(statement) && !held.isEmpty()) {
                    return Optional.of(bound.parameters().isEmpty() ? new GatewayAnswer.Deferred() : commit(held));
                }
                if (statement.startsWith(ASYNC)) {
                    return Optional.of(bound.parameters().<GatewayAnswer>map(values -> {
                        if (bound.transaction() == ClientStatement.Transaction.NONE) {
                            return new GatewayAnswer.Accepted("INSERT 0 0", "W-SGC-96: taken " + values);
                        }
                        held.add(values);
                        return new GatewayAnswer.Accepted("INSERT 0 0", "");
                    }).orElseGet(GatewayAnswer.Deferred::new));
                }
                return statement.startsWith("INSERT INTO transfers")
                        ? Optional.of(new GatewayAnswer.Refused("0A000", "E-SGC-20: no"))
                        : Optional.empty();
            };
            return new ClientStatements() {
                @Override
                public Optional<GatewayAnswer> decide(final ClientStatement bound, final SessionSearchPath searchPath,
                        final SessionRole role) {
                    return decisions.decide(bound, searchPath, role);
                }

                @Override
                public List<String> notices() {
                    final List<String> taken = List.copyOf(PostgresqlWireProtocolServerTest.this.notices);
                    PostgresqlWireProtocolServerTest.this.notices.clear();
                    return taken;
                }
            };
        }

        private static GatewayAnswer commit(final List<List<String>> held) {
            final boolean lost = held.stream().anyMatch(values -> values.contains("lost"));
            final String written = held.toString();
            held.clear();
            return lost ? new GatewayAnswer.EndsTransaction("ROLLBACK", new GatewayAnswer.Refused("58000",
                    "E-SGC-105: lost"))
                    : new GatewayAnswer.EndsTransaction("COMMIT", new GatewayAnswer.Accepted("COMMIT",
                            "W-SGC-96: committed " + written));
        }

        @Override
        public Optional<List<String>> describeGatewayStatement(final String statement) {
            return PostgresqlWireProtocolServerTest.this.gatewayStatements.describe(statement);
        }

        @Override
        public void loginEnded(final LoginKind kind, final boolean accepted) {
            PostgresqlWireProtocolServerTest.this.loginsEnded.add(kind + " " + accepted);
        }

        @Override
        public SessionLease leaseSession() {
            return PostgresqlWireProtocolServerTest.this.lease;
        }

        @Override
        public TokenAdmission admitTokenLogin(final String user, final String password) {
            PostgresqlWireProtocolServerTest.this.tokenLogins.add(user + " " + password);
            return PostgresqlWireProtocolServerTest.this.tokenAdmission;
        }

        @Override
        public Optional<GatewayAnswer> gatewayStatement(final String statement, final String sessionSchema,
                final String reference, final ClientSessionAccess access) {
            return PostgresqlWireProtocolServerTest.this.gatewayStatements.answer(statement, access);
        }
    }

    /** A raw protocol v3 client that logs in with a SCRAM-shaped exchange and reports each answer by its type. */
    private static final class Client implements AutoCloseable {
        private final SSLSocket socket;
        private final DataInputStream input;
        private final OutputStream output;
        private final String database;
        private final String password;

        private Client(final SSLSocket socket, final String database, final String password) throws IOException {
            this.socket = socket;
            this.input = new DataInputStream(socket.getInputStream());
            this.output = socket.getOutputStream();
            this.database = database;
            this.password = password;
        }

        static Client connect(final int port, final String database, final String password) throws IOException {
            return overTls(new Socket(InetAddress.getLoopbackAddress(), port), true, database, password);
        }

        static Client overTls(final Socket plain, final boolean sslRequest, final String database,
                final String password) throws IOException {
            if (sslRequest) {
                plain.getOutputStream().write(ByteBuffer.allocate(8).putInt(8).putInt(ReferenceConnector.SSL_REQUEST)
                        .array());
                assertThat(plain.getInputStream().read()).isEqualTo('S');
            }
            final SSLSocket tls = (SSLSocket) TestTls.trusting().getSocketFactory().createSocket(plain, "localhost",
                    plain.getPort(), true);
            final SSLParameters parameters = tls.getSSLParameters();
            parameters.setEndpointIdentificationAlgorithm("HTTPS");
            parameters.setApplicationProtocols(new String[] { "postgresql" });
            tls.setSSLParameters(parameters);
            tls.startHandshake();
            final Client client = new Client(tls, database, password);
            client.startup();
            return client;
        }

        private void startup() throws IOException {
            final byte[] body = text("user", "teller", "database", this.database, "");
            this.output.write(ByteBuffer.allocate(8 + body.length).putInt(8 + body.length)
                    .putInt(PostgresqlWireProtocolServer.PROTOCOL_3).put(body).array());
            this.output.flush();
        }

        String startupAnswer() throws IOException {
            return describe(PostgresqlMessage.read(this.input));
        }

        List<String> login() throws IOException {
            final List<String> answers = new ArrayList<>();
            while (true) {
                final PostgresqlMessage message = PostgresqlMessage.read(this.input);
                answers.add(describe(message));
                if (message.type() == 'R') {
                    final int kind = ByteBuffer.wrap(message.body()).getInt();
                    if (kind == 10 || kind == 11) {
                        send('p', text(kind == 10 ? this.password : "proof"));
                    } else if (kind == 3) {
                        send('p', text(this.password));
                    }
                } else if (message.type() == 'Z' || message.type() == 'E') {
                    return answers;
                }
            }
        }

        /** @return the answers until the gateway closes the connection */
        List<String> answersUntilEnd() throws IOException {
            final List<String> answers = new ArrayList<>();
            try {
                while (true) {
                    answers.add(describe(PostgresqlMessage.read(this.input)));
                }
            } catch (final java.io.EOFException | java.net.SocketException _) {
                return answers;
            }
        }

        List<String> query(final String sql) throws IOException {
            send('Q', text(sql));
            return answersUntilReady();
        }

        List<String> answersUntilReady() throws IOException {
            final List<String> answers = new ArrayList<>();
            while (true) {
                final PostgresqlMessage message = PostgresqlMessage.read(this.input);
                answers.add(describe(message));
                if (message.type() == 'Z') {
                    return answers;
                }
            }
        }

        void send(final char type, final byte[]... parts) throws IOException {
            final ByteArrayOutputStream body = new ByteArrayOutputStream();
            for (final byte[] part : parts) {
                body.writeBytes(part);
            }
            new PostgresqlMessage(type, body.toByteArray()).write(this.output);
        }

        private static String describe(final PostgresqlMessage message) {
            if (message.type() == 'Z' && message.transactionStatus() != 'I') {
                return "Z " + message.transactionStatus();
            }
            if (message.type() == 'D') {
                return "D " + String.join(",", message.values().stream().map(String::valueOf).toList());
            }
            if (message.type() != 'E' && message.type() != 'N') {
                return String.valueOf(message.type());
            }
            String sqlState = "";
            String text = "";
            for (final String field : new String(message.body(), StandardCharsets.UTF_8).split("\0")) {
                if (field.startsWith("C")) {
                    sqlState = field.substring(1);
                } else if (field.startsWith("M")) {
                    text = field.substring(1);
                }
            }
            return message.type() + " " + sqlState + " " + text;
        }

        @Override
        public void close() throws IOException {
            this.socket.close();
        }
    }
}
