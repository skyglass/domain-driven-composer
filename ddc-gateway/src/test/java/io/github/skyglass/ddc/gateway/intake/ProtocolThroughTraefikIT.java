package io.github.skyglass.ddc.gateway.intake;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.catchThrowableOfType;
import static org.awaitility.Awaitility.await;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.file.Files;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Properties;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;

import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.MethodOrderer;
import org.junit.jupiter.api.Order;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestMethodOrder;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.context.ApplicationContext;
import org.springframework.context.SmartLifecycle;
import org.springframework.test.annotation.DirtiesContext;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.testcontainers.containers.Container.ExecResult;
import org.testcontainers.containers.GenericContainer;
import org.testcontainers.images.builder.Transferable;

import io.github.skyglass.ddc.gateway.TestConfigurationDatabase;
import io.github.skyglass.ddc.gateway.TestProtocolConnector;
import io.github.skyglass.ddc.gateway.TraefikTcpEntryPoint;
import io.github.skyglass.ddc.gateway.access.OpenidReferenceDatabase;
import io.github.skyglass.ddc.testsupport.KeycloakFixture;
import io.github.skyglass.ddc.testsupport.SharedTestDatabase;
import io.github.skyglass.ddc.testsupport.TestCertificateAuthority;
import io.github.skyglass.ddc.testsupport.TestNetwork;

/**
 * The PostgreSQL protocol through Traefik's TCP entry point with TLS passed through (ADR-181), end to end: the JDBC
 * driver and {@code psql} log in with a password and with the real Keycloak's token, after an {@code SSLRequest} and with
 * direct TLS, to an instance that presents a certificate of the gateway's own (ADR-161); the session limit refuses one
 * more session while readiness still answers; and a drain ends idle sessions at once and lets a transaction finish.
 */
@Tag("Slow")
@Tag("ReverseProxy") // Traefik of its own, beside the shared Keycloak (ADR-35)
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT, properties = {
        "ddc.gateway.protocol.max-sessions=" + ProtocolThroughTraefikIT.SESSION_LIMIT,
        "ddc.gateway.protocol.drain-timeout=4s" })
@DirtiesContext(classMode = DirtiesContext.ClassMode.AFTER_CLASS) // the last test drains the instance
@TestMethodOrder(MethodOrderer.OrderAnnotation.class)
class ProtocolThroughTraefikIT {
    static final int SESSION_LIMIT = 3;
    private static final int PORT = TestProtocolConnector.freePort();
    private static final String CA_FILE = "/gateway-ca.pem";
    private static final String PASSWORDS_FILE = "/tmp/pgpass";
    private static TraefikTcpEntryPoint traefik;
    private static GenericContainer<?> psql;

    @Autowired
    private ApplicationContext application;

    @LocalServerPort
    private int httpPort;

    @DynamicPropertySource
    static void gateway(final DynamicPropertyRegistry registry) {
        TestConfigurationDatabase.register(registry);
        TestProtocolConnector.register(registry, PORT, TestCertificateAuthority.gateways());
        OpenidReferenceDatabase.register(registry);
    }

    @BeforeAll
    @SuppressWarnings("resource") // closed in stop()
    static void start() throws Exception {
        traefik = new TraefikTcpEntryPoint(PORT);
        psql = new GenericContainer<>(SharedTestDatabase.IMAGE)
                .withNetwork(TestNetwork.shared())
                .withCopyToContainer(Transferable.of(Files.readString(TestCertificateAuthority.gateways()
                        .caCertificate())), CA_FILE)
                .withEnv("PGPASSFILE", PASSWORDS_FILE)
                .withCommand("sleep", "infinity");
        psql.start();
    }

    @AfterAll
    static void stop() {
        if (psql != null) {
            psql.close();
        }
        if (traefik != null) {
            traefik.close();
        }
    }

    // [itest -> dsn~postgresql-protocol-entry-point~1]
    // [itest -> dsn~database-certificate-at-the-gateway~1]
    @Order(1)
    @ParameterizedTest
    @ValueSource(strings = { "postgres", "direct" })
    void theJdbcDriverLogsInThroughTraefikWithAPasswordAndAToken(final String negotiation) throws SQLException {
        try (Connection session = DriverManager.getConnection(throughTraefik("&channelBinding=disable&sslNegotiation="
                + negotiation), login("ben", OpenidReferenceDatabase.BEN_PASSWORD))) {
            assertThat(currentUser(session)).isEqualTo("ben");
        }
        try (Connection session = DriverManager.getConnection(throughTraefik("&sslNegotiation=" + negotiation),
                login("bank_app", tokenWithTheDatabaseScope("bank-app")))) {
            assertThat(currentUser(session)).isEqualTo("bank_app");
        }
    }

    // [itest -> dsn~database-certificate-at-the-gateway~1]
    @Order(2)
    @Test
    void aPasswordLoginWithTheDriversDefaultChannelBindingIsRefusedWithItsFix() {
        final SQLException refusal = catchThrowableOfType(SQLException.class, () -> DriverManager.getConnection(
                throughTraefik(""), login("ben", OpenidReferenceDatabase.BEN_PASSWORD)));
        assertThat(refusal.getMessage()).contains("E-PG-9").contains("channel_binding=disable");
    }

    // [itest -> dsn~postgresql-protocol-entry-point~1]
    @Order(3)
    @ParameterizedTest
    @ValueSource(strings = { "postgres", "direct" })
    void psqlLogsInThroughTraefikWithAPasswordAndAToken(final String negotiation) throws Exception {
        assertThat(psql("ben", OpenidReferenceDatabase.BEN_PASSWORD, "channel_binding=disable sslnegotiation="
                + negotiation)).isEqualTo("ben");
        assertThat(psql("bank_app", tokenWithTheDatabaseScope("bank-app"), "sslnegotiation=" + negotiation))
                .isEqualTo("bank_app");
    }

    // [itest -> dsn~postgresql-protocol-entry-point~1]
    @Order(4)
    @Test
    void oneSessionMoreThanTheLimitIsRefusedWhileReadinessStillAnswers() throws Exception {
        final List<Connection> sessions = new ArrayList<>();
        try {
            for (int i = 0; i < SESSION_LIMIT; i++) {
                sessions.add(benThroughTraefik());
            }
            final SQLException refusal = catchThrowableOfType(SQLException.class, this::benThroughTraefik);
            assertThat(refusal.getSQLState()).isEqualTo("53300");
            assertThat(refusal.getMessage()).contains("E-DDC-41");
            assertThat(readiness()).isEqualTo(200);
        } finally {
            for (final Connection session : sessions) {
                session.close();
            }
        }
    }

    // [itest -> dsn~postgresql-protocol-entry-point~1]
    @Order(5)
    @Test
    void aDrainEndsIdleSessionsAtOnceAndLetsATransactionFinish() throws Exception {
        try (Connection idle = benThroughTraefik(); Connection working = benThroughTraefik();
                Statement transaction = working.createStatement()) {
            working.setAutoCommit(false);
            transaction.executeQuery("SELECT count(*) FROM granted").close();
            final CountDownLatch stopped = new CountDownLatch(1);
            final SmartLifecycle drain = this.application.getBean("protocolDrain", SmartLifecycle.class);
            Thread.ofVirtual().start(() -> drain.stop(stopped::countDown));
            await().atMost(Duration.ofSeconds(3)).untilAsserted(() -> {
                final SQLException ended = catchThrowableOfType(SQLException.class, () -> currentUser(idle));
                assertThat((Throwable) ended).isNotNull();
                assertThat(ended.getMessage()).contains("E-DDC-42");
            });
            assertThat((Throwable) catchThrowableOfType(SQLException.class, this::benThroughTraefik))
                    .as("a draining instance takes no new session").isNotNull();
            transaction.executeQuery("SELECT count(*) FROM granted").close();
            working.commit();
            assertThat(stopped.await(10, TimeUnit.SECONDS)).isTrue();
        }
    }

    private Connection benThroughTraefik() throws SQLException {
        return DriverManager.getConnection(throughTraefik("&channelBinding=disable"),
                login("ben", OpenidReferenceDatabase.BEN_PASSWORD));
    }

    private int readiness() throws Exception {
        try (HttpClient client = HttpClient.newBuilder().version(HttpClient.Version.HTTP_2).build()) {
            return client.send(HttpRequest.newBuilder(URI.create("http://localhost:" + this.httpPort
                    + "/actuator/health/readiness")).build(), HttpResponse.BodyHandlers.discarding()).statusCode();
        }
    }

    private static String throughTraefik(final String options) {
        return "jdbc:postgresql://localhost:" + traefik.port() + "/" + OpenidReferenceDatabase.REFERENCE
                + "?sslmode=verify-full&sslrootcert=" + TestCertificateAuthority.gateways().caCertificate() + options;
    }

    private static String psql(final String role, final String password, final String options) throws Exception {
        psql.copyFileToContainer(Transferable.of("*:*:*:" + role + ":" + password + "\n", 0600), PASSWORDS_FILE);
        final ExecResult result = psql.execInContainer("psql", "host=" + TraefikTcpEntryPoint.NETWORK_ALIAS + " port="
                + TraefikTcpEntryPoint.PORT + " dbname=" + OpenidReferenceDatabase.REFERENCE + " user=" + role
                + " sslmode=verify-full sslrootcert=" + CA_FILE + " " + options, "-w", "-tAc", "SELECT current_user");
        assertThat(result.getExitCode()).as(result.getStderr()).isZero();
        return result.getStdout().strip();
    }

    private static String tokenWithTheDatabaseScope(final String client) {
        return KeycloakFixture.field(KeycloakFixture.shared().requestToken(Map.of("grant_type", "client_credentials",
                "client_id", client, "client_secret", KeycloakFixture.clientSecret(client), "scope",
                OpenidReferenceDatabase.DATABASE_SCOPE), null), "access_token");
    }

    private static Properties login(final String role, final String password) {
        final Properties login = new Properties();
        login.setProperty("user", role);
        login.setProperty("password", password);
        return login;
    }

    private static String currentUser(final Connection session) throws SQLException {
        try (Statement statement = session.createStatement();
                ResultSet user = statement.executeQuery("SELECT current_user")) {
            user.next();
            return user.getString(1);
        }
    }
}
