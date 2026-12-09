package io.github.skyglass.ddc.gateway.intake;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.io.InputStream;
import java.io.StringReader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.time.Duration;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Properties;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;

import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.postgresql.PGConnection;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.testcontainers.containers.GenericContainer;
import org.testcontainers.containers.startupcheck.OneShotStartupCheckStrategy;
import org.testcontainers.images.builder.Transferable;
import org.testcontainers.postgresql.PostgreSQLContainer;

import io.github.skyglass.ddc.gateway.TestConfigurationDatabase;
import io.github.skyglass.ddc.gateway.TestProtocolConnector;
import io.github.skyglass.ddc.testsupport.SharedTestDatabase;
import io.github.skyglass.ddc.testsupport.TestCertificateAuthority;
import io.github.skyglass.ddc.testsupport.TestNetwork;

/**
 * Works exactly as with PostgreSQL: the JDBC driver, psycopg, pgx, and {@code psql} each run one conformance corpus
 * directly against the shared PostgreSQL and through the gateway, with {@code verify-full} on both sides, and get the
 * same answers; and each runs its driver features through the gateway: prepared statements, batches or pipelines,
 * {@code COPY}, and a cancel (maintainer, 2026-12-08).
 */
@Tag("Slow")
@Tag("ReverseProxy")
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
class StatementRoundTripIT {
    private static final String RESOURCES = "/io/github/skyglass/ddc/gateway/intake/round-trip/";
    private static final String ROLE = "round_trip_client";
    private static final String PASSWORD = UUID.randomUUID().toString();
    private static final String GATEWAY_DATABASE = "rewind-bank";
    private static final Duration RUN_TIMEOUT = Duration.ofMinutes(6);

    @DynamicPropertySource
    static void gateway(final DynamicPropertyRegistry registry) {
        TestConfigurationDatabase.register(registry);
        TestProtocolConnector.register(registry);
    }

    @BeforeAll
    static void createTheClientsRole() throws SQLException {
        asDba("DROP OWNED BY " + ROLE, "DROP ROLE " + ROLE);
        asDba("CREATE ROLE " + ROLE + " LOGIN PASSWORD '" + PASSWORD + "'", "GRANT CREATE ON SCHEMA public TO " + ROLE,
                "GRANT CREATE ON DATABASE " + SharedTestDatabase.container().getDatabaseName() + " TO " + ROLE);
    }

    @AfterAll
    static void dropTheClientsRole() throws SQLException {
        asDba("DROP OWNED BY " + ROLE, "DROP ROLE " + ROLE);
    }

    // [itest -> dsn~wire-protocol-through-plugin~1]
    // [itest -> dsn~forwarded-client-login~1]
    // [itest -> dsn~database-certificate-at-the-gateway~1]
    @Test
    void theJdbcDriverGetsTheSameAnswersThroughTheGatewayAndItsFeaturesWork() throws Exception {
        final String database = SharedTestDatabase.container().getDatabaseName();
        assertThat(jdbcCorpus(TestProtocolConnector.jdbcUrl(GATEWAY_DATABASE, "")))
                .isEqualTo(jdbcCorpus(SharedTestDatabase.verifiedJdbcUrl()))
                .anyMatch(line -> line.contains("42501")).anyMatch(line -> line.contains(ROLE));
        assertThat(database).isNotBlank();
        try (Connection connection = DriverManager.getConnection(TestProtocolConnector.jdbcUrl(GATEWAY_DATABASE,
                "&channelBinding=require"), login()); Statement statement = connection.createStatement()) {
            statement.execute("DROP TABLE IF EXISTS round_trip_jdbc");
            statement.execute("CREATE TABLE round_trip_jdbc (id int, v text)");
            try (PreparedStatement insert = connection.prepareStatement("INSERT INTO round_trip_jdbc VALUES (?, ?)")) {
                for (int number = 0; number < 3; number++) {
                    insert.setInt(1, number);
                    insert.setString(2, "b");
                    insert.addBatch();
                }
                assertThat(insert.executeBatch()).containsExactly(1, 1, 1);
            }
            assertThat(connection.unwrap(PGConnection.class).getCopyAPI().copyIn(
                    "COPY round_trip_jdbc (id, v) FROM STDIN", new StringReader("4\tc\n5\tc\n"))).isEqualTo(2);
            final CompletableFuture<Void> cancel = CompletableFuture.runAsync(() -> cancel(statement),
                    CompletableFuture.delayedExecutor(500, TimeUnit.MILLISECONDS));
            assertThat(sqlStateOf(() -> statement.execute("SELECT pg_sleep(5)"))).isEqualTo("57014");
            cancel.get(10, TimeUnit.SECONDS);
            statement.execute("DROP TABLE round_trip_jdbc");
        }
    }

    // [itest -> dsn~wire-protocol-through-plugin~1]
    @Test
    void psycopgGetsTheSameAnswersThroughTheGatewayAndItsFeaturesWork() throws IOException {
        assertTheSameAnswersAndWorkingFeatures(run(new GenericContainer<>("python:3.12-slim")
                .withEnv("PIP_DISABLE_PIP_VERSION_CHECK", "1").withEnv("PIP_ROOT_USER_ACTION", "ignore"),
                "round_trip.py", "pip install -q 'psycopg[binary]==3.3.9' && ", "python /rt/round_trip.py"));
    }

    // [itest -> dsn~wire-protocol-through-plugin~1]
    @Test
    void pgxGetsTheSameAnswersThroughTheGatewayAndItsFeaturesWork() throws IOException {
        assertTheSameAnswersAndWorkingFeatures(run(new GenericContainer<>("golang:1.25").withEnv("GOTELEMETRY", "off")
                .withEnv("GOFLAGS", "-mod=mod"), "round_trip.go",
                "cd /rt && go mod init roundtrip >/dev/null 2>&1 && go get github.com/jackc/pgx/v5@v5.13.0 >/dev/null 2>&1 "
                        + "&& go build -o round_trip . && ", "/rt/round_trip"));
    }

    // [itest -> dsn~wire-protocol-through-plugin~1]
    @Test
    void psqlGetsTheSameAnswersThroughTheGatewayAndItsFeaturesWork() throws IOException {
        assertTheSameAnswersAndWorkingFeatures(run(new GenericContainer<>(SharedTestDatabase.IMAGE)
                .withCreateContainerCmdModifier(command -> command.withEntrypoint("sh")), "round-trip.sh", "",
                "sh /rt/round-trip.sh"));
    }

    private static void assertTheSameAnswersAndWorkingFeatures(final Map<String, List<String>> output) {
        assertThat(output.get("gateway")).as("the corpus through the gateway").filteredOn(line -> line.startsWith("LINE"))
                .isNotEmpty().isEqualTo(output.get("direct").stream().filter(line -> line.startsWith("LINE")).toList());
        assertThat(output.get("gateway")).filteredOn(line -> line.startsWith("FEATURE")).hasSize(5)
                .allMatch(line -> line.split(" ")[2].equals("ok"), "every feature works");
        assertThat(output.get("gateway")).filteredOn(line -> line.startsWith("FEATURE gateway-schema ok"))
                .singleElement().asString().contains("CREATE GATEWAY SCHEMA", "PASS_THROUGH", "DROP GATEWAY SCHEMA");
        assertThat(output.get("gateway")).contains("DONE");
    }

    /** Runs the program against the shared PostgreSQL directly, then through the gateway, in one container. */
    private Map<String, List<String>> run(final GenericContainer<?> container, final String program,
            final String prepare, final String command) throws IOException {
        SharedTestDatabase.exposeHostPorts(TestProtocolConnector.port());
        final PostgreSQLContainer database = SharedTestDatabase.container();
        final String arguments = " " + ROLE + " " + PASSWORD + " /rt/ca.pem /rt/conformance-corpus.sql";
        final String script = prepare + "echo TARGET direct && " + command + " " + SharedTestDatabase.NETWORK_ALIAS
                + " 5432 " + database.getDatabaseName() + arguments + " && echo TARGET gateway && " + command
                + " host.testcontainers.internal " + TestProtocolConnector.port() + " " + GATEWAY_DATABASE + arguments;
        final Map<String, List<String>> output = new LinkedHashMap<>();
        final List<String> current = new ArrayList<>();
        try (GenericContainer<?> client = container.withNetwork(TestNetwork.shared())
                .withCopyToContainer(Transferable.of(resource(program)), "/rt/" + program)
                .withCopyToContainer(Transferable.of(resource("conformance-corpus.sql")), "/rt/conformance-corpus.sql")
                .withCopyToContainer(Transferable.of(Files.readAllBytes(TestCertificateAuthority.shared()
                        .caCertificate())), "/rt/ca.pem")
                .withCommand(program.endsWith(".sh") ? new String[] { "-c", script } : new String[] { "sh", "-c", script })
                .withStartupCheckStrategy(new OneShotStartupCheckStrategy().withTimeout(RUN_TIMEOUT))
                .withStartupAttempts(2)) {
            client.start();
            // read once the program has exited: a log consumer may still be receiving its last lines
            collect(client.getLogs(), output, current);
        }
        return output;
    }

    private static void collect(final String text, final Map<String, List<String>> output,
            final List<String> current) {
        for (final String line : text.split("\n")) {
            final String stripped = line.strip();
            if (stripped.startsWith("TARGET ")) {
                output.put(stripped.substring(7), new ArrayList<>());
                current.clear();
                current.add(stripped.substring(7));
            } else if (!current.isEmpty() && !stripped.isEmpty()) {
                output.get(current.getFirst()).add(stripped);
            }
        }
    }

    private static List<String> jdbcCorpus(final String url) throws SQLException, IOException {
        final List<String> answers = new ArrayList<>();
        try (Connection connection = DriverManager.getConnection(url, login());
                Statement statement = connection.createStatement()) {
            for (final String sql : new String(resource("conformance-corpus.sql"), StandardCharsets.UTF_8).split("\n")) {
                if (!sql.isBlank()) {
                    answers.add(answer(statement, sql));
                }
            }
        }
        return answers;
    }

    private static String answer(final Statement statement, final String sql) {
        try {
            if (!statement.execute(sql)) {
                return sql + " -> " + statement.getUpdateCount();
            }
            final StringBuilder rows = new StringBuilder(sql).append(" ->");
            try (ResultSet result = statement.getResultSet()) {
                while (result.next()) {
                    for (int column = 1; column <= result.getMetaData().getColumnCount(); column++) {
                        rows.append(' ').append(result.getMetaData().getColumnTypeName(column)).append('=')
                                .append(result.getString(column));
                    }
                }
            }
            return rows.toString();
        } catch (final SQLException exception) {
            return sql + " -> " + exception.getSQLState() + " " + exception.getMessage();
        }
    }

    private static void cancel(final Statement statement) {
        try {
            statement.cancel();
        } catch (final SQLException exception) {
            throw new IllegalStateException(exception);
        }
    }

    private interface SqlAction {
        void run() throws SQLException;
    }

    private static String sqlStateOf(final SqlAction action) {
        try {
            action.run();
            return "none";
        } catch (final SQLException exception) {
            return exception.getSQLState();
        }
    }

    private static Properties login() {
        final Properties login = new Properties();
        login.setProperty("user", ROLE);
        login.setProperty("password", PASSWORD);
        return login;
    }

    private static byte[] resource(final String name) throws IOException {
        try (InputStream input = StatementRoundTripIT.class.getResourceAsStream(RESOURCES + name)) {
            return input.readAllBytes();
        }
    }

    private static void asDba(final String... statements) throws SQLException {
        final PostgreSQLContainer container = SharedTestDatabase.container();
        try (Connection connection = DriverManager.getConnection(SharedTestDatabase.verifiedJdbcUrl(),
                container.getUsername(), container.getPassword()); Statement statement = connection.createStatement()) {
            for (final String sql : statements) {
                try {
                    statement.execute(sql);
                } catch (final SQLException exception) {
                    if (!"42704".equals(exception.getSQLState())) {
                        throw exception;
                    }
                }
            }
        }
    }
}
