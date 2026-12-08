package io.github.skyglass.ddc.gateway.study;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.io.StringReader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.GeneralSecurityException;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.time.Duration;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Properties;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;

import io.github.skyglass.ddc.testsupport.SharedTestDatabase;
import io.github.skyglass.ddc.testsupport.TestCertificateAuthority;
import org.awaitility.Awaitility;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.postgresql.PGConnection;
import org.postgresql.PGProperty;
import org.postgresql.util.DriverInfo;
import org.testcontainers.containers.GenericContainer;
import org.testcontainers.containers.output.OutputFrame;
import org.testcontainers.containers.startupcheck.OneShotStartupCheckStrategy;
import org.testcontainers.images.builder.Transferable;
import org.testcontainers.postgresql.PostgreSQLContainer;

/**
 * Which protocol PostgreSQL's drivers speak (probe-which-protocol-postgresql-drivers-speak): each driver runs the same
 * steps through {@link RecordingPostgresqlProxy}, which stands where the gateway will stand, once with TLS and once in
 * plain text to PostgreSQL. The results and transcripts go to {@code target/driver-protocol/}, and from there to
 * {@code doc/experiments/driver-protocol.md}. It runs only on demand.
 *
 * <p>The verified mode is the gateway's (ADR-161): PostgreSQL has a certificate of {@link TestCertificateAuthority}, the
 * proxy presents that certificate and key and verifies PostgreSQL against the CA and its host name, and every driver
 * verifies the proxy with {@code verify-full}; every statement kind comes back intact, and a wrong CA or host name is
 * refused.
 */
@Tag("Benchmark")
@Tag("ReverseProxy")
class DriverProtocolProbeIT {
    private static final Path OUTPUT = Path.of("target", "driver-protocol");
    private static final String RESOURCES = "/io/github/skyglass/ddc/gateway/study/driver-protocol/";
    private static final String CONTAINER_HOST = "host.testcontainers.internal";
    private static final Duration PROBE_TIMEOUT = Duration.ofMinutes(15);
    /**
     * tls: the proxy presents its own certificate and talks TLS to PostgreSQL; plain: its own certificate, and plain text
     * to PostgreSQL; verified: PostgreSQL's own certificate and key, and TLS to PostgreSQL verified against its CA and
     * host name.
     */
    private static final List<String> MODES = List.of("tls", "plain", "verified");
    /** The steps that must succeed through the verified proxy, for every driver that has them. */
    private static final List<String> VERIFIED_OK = List.of("require", "verify-full", "direct-tls",
            "channel-binding-require", "channel-binding-disable", "simple", "simple-in-session", "extended", "batch",
            "copy", "after-idle", "reconnect");
    /** The steps that must fail: an unknown root, a cancelled statement, a dropped connection. */
    private static final List<String> VERIFIED_ERROR = List.of("verify-full-untrusted", "cancel", "after-drop");

    private final Map<String, List<String>> results = new LinkedHashMap<>();

    @Test
    @SuppressWarnings("resource") // closed in the finally block
    void recordsWhatEveryDriverSends() throws Exception {
        Files.createDirectories(OUTPUT);
        final TestCertificateAuthority authority = TestCertificateAuthority.shared();
        final PostgreSQLContainer postgresql = new PostgreSQLContainer(SharedTestDatabase.IMAGE)
                .withCopyToContainer(Transferable.of(Files.readAllBytes(authority.serverCertificate()), 0644),
                        "/certs/server.pem")
                .withCopyToContainer(Transferable.of(Files.readAllBytes(authority.serverKey()), 0600),
                        "/certs/server.key")
                .withCreateContainerCmdModifier(command -> command.withEntrypoint("sh", "-c",
                        "install -o postgres -g postgres -m 0600 /certs/server.key /var/lib/postgresql/server.key "
                                + "&& exec docker-entrypoint.sh \"$0\" \"$@\""))
                .withCommand("postgres", "-c", "ssl=on", "-c", "ssl_cert_file=/certs/server.pem", "-c",
                        "ssl_key_file=/var/lib/postgresql/server.key");
        postgresql.start();
        final Map<String, RecordingPostgresqlProxy> proxies = new LinkedHashMap<>();
        try {
            for (final String mode : List.of("tls", "plain")) {
                proxies.put(mode, RecordingPostgresqlProxy.start(postgresql.getHost(), postgresql.getMappedPort(5432),
                        "tls".equals(mode), OUTPUT));
            }
            proxies.put("verified", RecordingPostgresqlProxy.start(postgresql.getHost(),
                    postgresql.getMappedPort(5432), authority.serverKeystore(),
                    TestCertificateAuthority.KEYSTORE_PASSWORD,
                    new RecordingPostgresqlProxy.Verification(authority.caCertificate(), "localhost")));
            for (final String mode : MODES) {
                Files.writeString(OUTPUT.resolve("root-" + mode + ".pem"), rootOf(mode, proxies));
            }
            refusesAWrongCaOrHostName(postgresql, authority);
            SharedTestDatabase.exposeHostPorts(proxies.values().stream().mapToInt(RecordingPostgresqlProxy::port)
                    .toArray());
            for (final String mode : MODES) {
                jdbc(proxies.get(mode), mode, postgresql);
            }
            probe("psycopg", new GenericContainer<>("python:3.12-slim").withEnv("PIP_DISABLE_PIP_VERSION_CHECK", "1")
                    .withEnv("PIP_ROOT_USER_ACTION", "ignore"), "probe.py",
                    "pip install -q 'psycopg[binary]' && ", "python /probe/probe.py", proxies, postgresql);
            probe("pgx", new GenericContainer<>("golang:1.25").withEnv("GOTELEMETRY", "off").withEnv("GOFLAGS", "-mod=mod"),
                    "probe.go", "cd /probe && go mod init probe >/dev/null 2>&1 && go get github.com/jackc/pgx/v5@latest "
                            + ">/dev/null 2>&1 && go build -o probe . && found=$(cd $(go env GOMODCACHE)/github.com/jackc/pgx/v5@* "
                            + "&& grep -rls OAUTHBEARER --include='*.go' . | grep -v _test | tr '\\n' ' ') && { [ -n \"$found\" ] "
                            + "&& echo \"OAUTH offered (OAUTHBEARER in $found)\" || echo 'OAUTH not offered'; } && ",
                    "./probe", proxies, postgresql);
            probe("psql", new GenericContainer<>(SharedTestDatabase.IMAGE)
                    .withCreateContainerCmdModifier(command -> command.withEntrypoint("sh")), "probe.sh", "",
                    "sh /probe/probe.sh", proxies, postgresql);
        } finally {
            for (final RecordingPostgresqlProxy proxy : proxies.values()) {
                proxy.close();
            }
            postgresql.stop();
            writeReport(proxies);
        }
        for (final String driver : List.of("jdbc", "psycopg", "pgx", "psql")) {
            for (final String mode : MODES) {
                assertThat(this.results.get(driver + "/" + mode)).as(driver + "/" + mode)
                        .anyMatch(line -> line.startsWith("RESULT require "));
            }
            final List<String> verified = this.results.get(driver + "/verified");
            for (final String line : verified) {
                final String[] parts = line.split(" ", 4);
                if (parts.length > 2 && "RESULT".equals(parts[0]) && VERIFIED_OK.contains(parts[1])) {
                    assertThat(parts[2]).as(driver + " " + line).isEqualTo("ok");
                } else if (parts.length > 2 && "RESULT".equals(parts[0]) && VERIFIED_ERROR.contains(parts[1])) {
                    assertThat(parts[2]).as(driver + " " + line).isEqualTo("error");
                }
            }
            for (final String step : List.of("verify-full", "direct-tls", "simple", "extended", "batch", "copy")) {
                assertThat(verified).as(driver + " " + step).anyMatch(line -> line.startsWith("RESULT " + step + " ok"));
            }
        }
        assertThat(this.results.get("refusal/verified")).containsExactly("RESULT wrong-ca refused",
                "RESULT wrong-host refused");
    }

    private static String rootOf(final String mode, final Map<String, RecordingPostgresqlProxy> proxies)
            throws IOException {
        return "verified".equals(mode) ? Files.readString(TestCertificateAuthority.shared().caCertificate())
                : proxies.get(mode).certificatePem();
    }

    /** A proxy that trusts another CA, or expects another host name, refuses PostgreSQL, and the client gets no session. */
    private void refusesAWrongCaOrHostName(final PostgreSQLContainer postgresql,
            final TestCertificateAuthority authority) throws IOException, GeneralSecurityException {
        final Map<String, RecordingPostgresqlProxy.Verification> wrong = new LinkedHashMap<>();
        wrong.put("wrong-ca", new RecordingPostgresqlProxy.Verification(
                TestCertificateAuthority.untrusted(OUTPUT.toAbsolutePath()), "localhost"));
        wrong.put("wrong-host", new RecordingPostgresqlProxy.Verification(authority.caCertificate(), "wrong.example"));
        final Properties login = new Properties();
        login.setProperty("user", postgresql.getUsername());
        login.setProperty("password", postgresql.getPassword());
        for (final Map.Entry<String, RecordingPostgresqlProxy.Verification> entry : wrong.entrySet()) {
            try (RecordingPostgresqlProxy proxy = RecordingPostgresqlProxy.start(postgresql.getHost(),
                    postgresql.getMappedPort(5432), authority.serverKeystore(),
                    TestCertificateAuthority.KEYSTORE_PASSWORD, entry.getValue())) {
                try (Connection connection = DriverManager.getConnection("jdbc:postgresql://localhost:" + proxy.port()
                        + "/" + postgresql.getDatabaseName() + "?sslmode=require&connectTimeout=10", login)) {
                    remember("refusal/verified", "RESULT " + entry.getKey() + " accepted " + connection.isValid(1));
                } catch (final SQLException _) {
                    remember("refusal/verified", "RESULT " + entry.getKey() + " refused");
                }
            }
        }
    }

    private void probe(final String driver, final GenericContainer<?> container, final String script,
            final String prepare, final String run, final Map<String, RecordingPostgresqlProxy> proxies,
            final PostgreSQLContainer postgresql) throws IOException {
        final StringBuilder command = new StringBuilder(prepare);
        for (final String mode : MODES) {
            command.append("echo MODE ").append(mode).append(" && ").append(run).append(' ').append(CONTAINER_HOST)
                    .append(' ').append(proxies.get(mode).port()).append(' ').append(postgresql.getDatabaseName())
                    .append(' ').append(postgresql.getUsername()).append(' ').append(postgresql.getPassword())
                    .append(" /probe/root-").append(mode).append(".pem; ");
        }
        final AtomicReference<String> mode = new AtomicReference<>(MODES.getFirst());
        try (GenericContainer<?> probe = container
                .withCopyToContainer(Transferable.of(resource(script)), "/probe/" + script)
                .withCopyToContainer(Transferable.of(proxies.get("tls").certificatePem()), "/probe/root-tls.pem")
                .withCopyToContainer(Transferable.of(proxies.get("plain").certificatePem()), "/probe/root-plain.pem")
                .withCopyToContainer(Transferable.of(rootOf("verified", proxies)), "/probe/root-verified.pem")
                .withCommand(script.endsWith(".sh") ? new String[] { "-c", command.toString() }
                        : new String[] { "sh", "-c", command.toString() })
                .withLogConsumer(frame -> follow(driver, frame, mode, proxies))
                .withStartupCheckStrategy(new OneShotStartupCheckStrategy().withTimeout(PROBE_TIMEOUT))
                // Podman may break the pipe of the first copy into a container whose image it has just pulled.
                .withStartupAttempts(2)) {
            probe.start();
        }
    }

    private void follow(final String driver, final OutputFrame frame, final AtomicReference<String> mode,
            final Map<String, RecordingPostgresqlProxy> proxies) {
        for (final String line : frame.getUtf8String().split("\n")) {
            final String text = line.strip();
            if (text.startsWith("MODE ")) {
                mode.set(text.substring(5));
            } else if (text.startsWith("STEP ")) {
                proxies.get(mode.get()).label(driver + "/" + mode.get() + "/" + text.substring(5));
            } else if (text.equals("DROP-NOW")) {
                proxies.get(mode.get()).dropConnections();
            } else if (text.startsWith("RESULT ") || text.startsWith("VERSION ") || text.startsWith("OAUTH ")
                    || text.startsWith("NOTE ")) {
                remember(driver + "/" + mode.get(), text);
            }
        }
    }

    private synchronized void remember(final String key, final String line) {
        this.results.computeIfAbsent(key, _ -> new ArrayList<>()).add(line);
    }

    private void jdbc(final RecordingPostgresqlProxy proxy, final String mode, final PostgreSQLContainer postgresql) {
        final String key = "jdbc/" + mode;
        final String url = "jdbc:postgresql://localhost:" + proxy.port() + "/" + postgresql.getDatabaseName()
                + "?connectTimeout=10&";
        final Properties login = new Properties();
        login.setProperty("user", postgresql.getUsername());
        login.setProperty("password", postgresql.getPassword());
        final String root = OUTPUT.resolve("root-" + mode + ".pem").toAbsolutePath().toString();
        remember(key, "VERSION pgjdbc " + DriverInfo.DRIVER_VERSION);
        final boolean oauth = Arrays.stream(PGProperty.values())
                .anyMatch(property -> property.getName().toLowerCase(Locale.ROOT).contains("oauth"));
        remember(key, "OAUTH " + (oauth ? "offered" : "not offered"));
        jdbcStep(proxy, key, "require", () -> one(url + "sslmode=require", login));
        jdbcStep(proxy, key, "verify-full-untrusted", () -> one(url
                + "sslmode=verify-full&sslfactory=org.postgresql.ssl.DefaultJavaSSLFactory", login));
        jdbcStep(proxy, key, "verify-full", () -> one(url + "sslmode=verify-full&sslrootcert=" + root, login));
        jdbcStep(proxy, key, "direct-tls", () -> one(url + "sslmode=verify-full&sslNegotiation=direct&sslrootcert="
                + root, login));
        jdbcStep(proxy, key, "channel-binding-require", () -> one(url + "sslmode=require&channelBinding=require",
                login));
        jdbcStep(proxy, key, "channel-binding-disable", () -> one(url + "sslmode=require&channelBinding=disable",
                login));
        jdbcStep(proxy, key, "simple", () -> one(url + "sslmode=require&channelBinding=disable&preferQueryMode=simple",
                login));
        proxy.label(key + "/session");
        try (Connection session = DriverManager.getConnection(url + "sslmode=require&channelBinding=disable", login)) {
            jdbcResult(key, "simple-in-session", () -> {
                try (Statement statement = session.createStatement()) {
                    statement.execute("DROP TABLE IF EXISTS probe_jdbc; CREATE TABLE probe_jdbc (id int, v text)");
                }
                return "created";
            });
            jdbcResult(key, "extended", () -> {
                try (PreparedStatement insert = session.prepareStatement("INSERT INTO probe_jdbc VALUES (?, ?)")) {
                    insert.setInt(1, 1);
                    insert.setString(2, "a");
                    return insert.executeUpdate();
                }
            });
            jdbcResult(key, "batch", () -> {
                try (PreparedStatement insert = session.prepareStatement("INSERT INTO probe_jdbc VALUES (?, ?)")) {
                    for (int number = 0; number < 3; number++) {
                        insert.setInt(1, number);
                        insert.setString(2, "b");
                        insert.addBatch();
                    }
                    return insert.executeBatch().length + " rows in a batch";
                }
            });
            jdbcResult(key, "copy", () -> session.unwrap(PGConnection.class).getCopyAPI()
                    .copyIn("COPY probe_jdbc (id, v) FROM STDIN", new StringReader("1\tc\n2\tc\n")) + " rows");
            jdbcResult(key, "cancel", () -> {
                try (Statement sleep = session.createStatement()) {
                    CompletableFuture.delayedExecutor(500, TimeUnit.MILLISECONDS).execute(() -> {
                        try {
                            sleep.cancel();
                        } catch (final SQLException _) {
                            // the result shows whether the cancel arrived
                        }
                    });
                    sleep.execute("SELECT pg_sleep(5)");
                    return "not cancelled";
                }
            });
            Awaitility.await().pollDelay(Duration.ofSeconds(6)).atMost(Duration.ofSeconds(7)).until(() -> true);
            jdbcResult(key, "after-idle", () -> query(session));
            proxy.dropConnections();
            jdbcResult(key, "after-drop", () -> query(session));
        } catch (final SQLException exception) {
            remember(key, "RESULT session error " + exception.getMessage());
        }
        jdbcStep(proxy, key, "reconnect", () -> one(url + "sslmode=require&channelBinding=disable", login));
    }

    private void jdbcStep(final RecordingPostgresqlProxy proxy, final String key, final String step,
            final SqlAction action) {
        proxy.label(key + "/" + step);
        jdbcResult(key, step, action);
    }

    private void jdbcResult(final String key, final String step, final SqlAction action) {
        try {
            remember(key, "RESULT " + step + " ok " + action.run());
        } catch (final SQLException | IOException exception) {
            remember(key, "RESULT " + step + " error " + exception.getClass().getSimpleName() + " "
                    + String.valueOf(exception.getMessage()).replace('\n', ' '));
        }
    }

    private static Object one(final String url, final Properties login) throws SQLException {
        try (Connection connection = DriverManager.getConnection(url, login)) {
            return query(connection);
        }
    }

    private static Object query(final Connection connection) throws SQLException {
        try (Statement statement = connection.createStatement(); ResultSet one = statement.executeQuery("SELECT 1")) {
            one.next();
            return one.getInt(1);
        }
    }

    private static String resource(final String name) throws IOException {
        try (var input = DriverProtocolProbeIT.class.getResourceAsStream(RESOURCES + name)) {
            return new String(input.readAllBytes(), StandardCharsets.UTF_8);
        }
    }

    private void writeReport(final Map<String, RecordingPostgresqlProxy> proxies) throws IOException {
        final StringBuilder report = new StringBuilder("# Driver protocol probe\n\n");
        this.results.forEach((key, lines) -> {
            report.append("## ").append(key).append("\n\n");
            lines.forEach(line -> report.append("    ").append(line).append('\n'));
            report.append('\n');
            final String[] parts = key.split("/");
            for (final String label : labels(proxies.get(parts[1]), key)) {
                for (final RecordingPostgresqlProxy.Recording recording : proxies.get(parts[1]).recordings(label)) {
                    final PostgresqlTranscript transcript = PostgresqlTranscript.of(recording.clientBytes(),
                            recording.serverBytes());
                    report.append("* `").append(label).append("` #").append(recording.number()).append(": client TLS ")
                            .append(recording.clientTls()).append("; upstream TLS ").append(recording.upstreamTls())
                            .append("; ").append(transcript.kind()).append(' ').append(transcript.protocolVersion())
                            .append("; parameters ").append(transcript.startupParameters()).append("; offered ")
                            .append(transcript.offeredMechanisms()).append("; chosen ")
                            .append(transcript.chosenMechanism()).append(" flag ").append(transcript.channelBindingFlag())
                            .append("; authenticated ").append(transcript.authenticated()).append("; messages ")
                            .append(transcript.messageSummary()).append("; executes per sync ")
                            .append(transcript.maxExecutesPerSync()).append("; copy ").append(transcript.copy())
                            .append("; statements ").append(transcript.statements()).append("; errors ")
                            .append(transcript.errors()).append(recording.failure().isEmpty() ? ""
                                    : "; failure " + recording.failure())
                            .append(recording.notes().isEmpty() ? "" : "; notes " + recording.notes()).append('\n');
                }
            }
            report.append('\n');
        });
        Files.writeString(OUTPUT.resolve("results.md"), report.toString());
    }

    private static List<String> labels(final RecordingPostgresqlProxy proxy, final String prefix) {
        final List<String> labels = new ArrayList<>();
        for (final String step : List.of("require", "verify-full-untrusted", "verify-full", "direct-tls",
                "channel-binding-require", "channel-binding-disable", "simple", "session", "extended", "batch", "copy",
                "cancel", "reconnect")) {
            if (!proxy.recordings(prefix + "/" + step).isEmpty()) {
                labels.add(prefix + "/" + step);
            }
        }
        return labels;
    }

    @FunctionalInterface
    private interface SqlAction {
        Object run() throws SQLException, IOException;
    }
}
