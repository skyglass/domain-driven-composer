package io.github.skyglass.ddc.gateway.study;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Properties;

import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.testcontainers.containers.Container.ExecResult;
import org.testcontainers.containers.GenericContainer;
import org.testcontainers.containers.wait.strategy.Wait;
import org.testcontainers.images.builder.Transferable;

import io.github.skyglass.ddc.gateway.TestProtocolConnector;
import io.github.skyglass.ddc.gateway.TraefikTcpEntryPoint;
import io.github.skyglass.ddc.testsupport.SharedTestDatabase;
import io.github.skyglass.ddc.testsupport.TestCertificateAuthority;
import io.github.skyglass.ddc.testsupport.TestNetwork;

/**
 * What {@code ddc-jdbc} costs against PostgreSQL's own driver, on Rewind Bank's data and work (ADR-193): the same
 * workload directly on PostgreSQL, through the gateway's PostgreSQL protocol, and with {@code ddc-jdbc} over the
 * gateway's WebSocket protocol, both through Traefik; and psycopg and pgx directly and through the gateway's PostgreSQL
 * protocol. The gateway runs in a JVM of its own, whose CPU time and heap it reads from its actuator. The results go to
 * {@code target/ddc-jdbc-benchmark/results.md}, and from there to {@code doc/experiments/ddc-jdbc-benchmark.md}.
 * It runs only on demand: {@code -Dbenchmark.volume=full} for Rewind Bank's full volume, {@code -Dbenchmark.repeats}
 * for the repeats (3 by default), {@code -Dbenchmark.paths=java-ddc-jdbc,...} for some paths only, and
 * {@code -Dbenchmark.profile=true} for a flight recording of the gateway in {@code gateway.jfr}.
 */
@Tag("Benchmark")
@Tag("ReverseProxy")
class DdcJdbcBenchmarkIT {
    private static final Path OUTPUT = Path.of("target", "ddc-jdbc-benchmark");
    private static final String RESOURCES = "/io/github/skyglass/ddc/gateway/study/benchmark/";
    private static final String REWIND_BANK = "rewind-bank";
    private static final int WEBSOCKET_PORT = 8765;
    private static final long SEED = 42;
    private static final Duration CLIENT_SETUP = Duration.ofMinutes(10);
    private static final String GATEWAY_CORES = "gateway.cpu-cores";
    private static final String GATEWAY_HEAP = "gateway.heap-mib";

    private final Map<String, Map<String, List<Double>>> results = new LinkedHashMap<>();
    private final List<String> selected = List.of(System.getProperty("benchmark.paths", "").split(","));

    // [itest -> dsn~benchmark-a-client-against-its-direct-baseline~1]
    @Test
    void measuresEveryPathOnTheSameDataAndWork() throws Exception {
        final String volume = System.getProperty("benchmark.volume", "default");
        final int repeats = Integer.getInteger("benchmark.repeats", 3);
        final RewindBankBenchmarkData data = RewindBankBenchmarkData.of(volume);
        final BenchmarkWorkload.Counts counts = BenchmarkWorkload.Counts.of(data.transfers());
        final Instant started = Instant.now();
        data.create();
        final int protocolPort = TestProtocolConnector.freePort();
        final int webSocketPort = TestProtocolConnector.freePort();
        try (BenchmarkGatewayProcess gateway = BenchmarkGatewayProcess.start(protocolPort, webSocketPort, "1g",
                OUTPUT.resolve("gateway.log"));
                TraefikTcpEntryPoint traefik = new TraefikTcpEntryPoint(List.of(
                        new TraefikTcpEntryPoint.EntryPoint("postgresql", TraefikTcpEntryPoint.PORT, protocolPort),
                        new TraefikTcpEntryPoint.EntryPoint("websocket", WEBSOCKET_PORT, webSocketPort)), true)) {
            final Path ca = TestCertificateAuthority.shared().caCertificate();
            java(gateway, "java-direct", SharedTestDatabase.verifiedJdbcUrl(), data, counts, repeats);
            java(gateway, "java-gateway-postgresql", TestProtocolConnector.jdbcUrl(traefik.port(TraefikTcpEntryPoint.PORT),
                    REWIND_BANK, ""), data, counts, repeats);
            java(gateway, "java-ddc-jdbc", "jdbc:ddc://localhost:" + traefik.port(WEBSOCKET_PORT) + "/" + REWIND_BANK
                    + "?sslrootcert=" + ca, data, counts, repeats);
            java(gateway, "java-ddc-jdbc-no-fetches-ahead", "jdbc:ddc://localhost:" + traefik.port(WEBSOCKET_PORT)
                    + "/" + REWIND_BANK + "?fetchesAhead=0&sslrootcert=" + ca, data, counts, repeats);
            java(gateway, "java-ddc-jdbc-no-proxy", "jdbc:ddc://localhost:" + webSocketPort + "/" + REWIND_BANK
                    + "?sslrootcert=" + ca, data, counts, repeats);
            if (selected("psycopg-direct") || selected("psycopg-gateway")) {
                client(gateway, "psycopg", new GenericContainer<>("python:3.12-slim")
                    .withEnv("PIP_DISABLE_PIP_VERSION_CHECK", "1").withEnv("PIP_ROOT_USER_ACTION", "ignore"),
                    "bench.py", "pip install -q 'psycopg[binary]'", List.of("python", "/bench/bench.py"), data, counts,
                    repeats);
            }
            if (selected("pgx-direct") || selected("pgx-gateway")) {
                client(gateway, "pgx", new GenericContainer<>("golang:1.25").withEnv("GOTELEMETRY", "off")
                    .withEnv("GOFLAGS", "-mod=mod"), "bench.go", "cd /bench && go mod init bench >/dev/null 2>&1 "
                            + "&& go get github.com/jackc/pgx/v5@latest >/dev/null 2>&1 && go build -o bench .",
                    List.of("/bench/bench"), data, counts, repeats);
            }
        } finally {
            data.drop();
        }
        final Path report = OUTPUT.resolve("results.md");
        Files.writeString(report, BenchmarkReport.markdown(this.results, volume, data, counts, repeats,
                Duration.between(started, Instant.now()), environment()));
        for (final Map<String, List<Double>> path : this.results.values()) {
            assertThat(path).containsKeys("read.p50", "write.p50", "transactions-per-second", "batch-rows-per-second",
                    "large-result.ms", GATEWAY_CORES).allSatisfy((metric, values) -> assertThat(values).hasSize(repeats));
        }
        assertThat(this.results).hasSize(this.selected.equals(List.of("")) ? 7 : this.selected.size());
    }

    private boolean selected(final String path) {
        return this.selected.equals(List.of("")) || this.selected.contains(path);
    }

    private void java(final BenchmarkGatewayProcess gateway, final String path, final String url,
            final RewindBankBenchmarkData data, final BenchmarkWorkload.Counts counts, final int repeats)
            throws SQLException {
        if (!selected(path)) {
            return;
        }
        final Properties login = data.login();
        try (Connection connection = DriverManager.getConnection(url, login)) {
            new BenchmarkWorkload(counts.warmUp(), data.accounts(), SEED).run(connection);
            final BenchmarkWorkload workload = new BenchmarkWorkload(counts, data.accounts(), SEED);
            for (int repeat = 0; repeat < repeats; repeat++) {
                final Map<String, Double> metrics = new LinkedHashMap<>();
                final BenchmarkGatewayProcess.Usage usage = gateway.measure(() -> {
                    try {
                        metrics.putAll(workload.run(connection));
                    } catch (final SQLException exception) {
                        throw new IllegalStateException(path + " failed", exception);
                    }
                });
                collect(path, metrics, usage);
            }
        }
    }

    @SuppressWarnings("resource") // closed by the try block
    private void client(final BenchmarkGatewayProcess gateway, final String driver, final GenericContainer<?> image,
            final String script, final String setup, final List<String> run, final RewindBankBenchmarkData data,
            final BenchmarkWorkload.Counts counts, final int repeats) throws IOException {
        try (GenericContainer<?> container = image.withNetwork(TestNetwork.shared())
                .withCopyToContainer(Transferable.of(resource(script)), "/bench/" + script)
                .withCopyToContainer(Transferable.of(Files.readAllBytes(TestCertificateAuthority.shared()
                        .caCertificate())), "/bench/ca.pem")
                .withCommand("sh", "-c", setup + " && echo BENCHMARK READY && sleep infinity")
                .waitingFor(Wait.forLogMessage(".*BENCHMARK READY.*", 1).withStartupTimeout(CLIENT_SETUP))) {
            container.start();
            for (final String[] target : List.of(new String[] { "direct", SharedTestDatabase.NETWORK_ALIAS,
                    SharedTestDatabase.container().getDatabaseName() }, new String[] { "gateway",
                            TraefikTcpEntryPoint.NETWORK_ALIAS, REWIND_BANK })) {
                if (!selected(driver + "-" + target[0])) {
                continue;
            }
            final List<String> command = new ArrayList<>(run);
                command.addAll(List.of(target[1], "5432", target[2], RewindBankBenchmarkData.ROLE, data.password(),
                        "/bench/ca.pem", String.valueOf(data.accounts()), String.valueOf(counts.largeRows()),
                        String.valueOf(repeats), String.valueOf(SEED)));
                final ExecResult[] answer = new ExecResult[1];
                final List<BenchmarkGatewayProcess.Usage> usage = new ArrayList<>();
                usage.add(gateway.measure(() -> answer[0] = exec(container, command)));
                if (answer[0].getExitCode() != 0) {
                    throw new IllegalStateException(driver + "-" + target[0] + " failed: " + answer[0].getStdout()
                            + answer[0].getStderr());
                }
                parse(driver + "-" + target[0], answer[0].getStdout(), usage.getFirst());
            }
        }
    }

    private static ExecResult exec(final GenericContainer<?> container, final List<String> command) {
        try {
            return container.execInContainer(command.toArray(String[]::new));
        } catch (final IOException exception) {
            throw new UncheckedIOException(exception);
        } catch (final InterruptedException exception) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException(exception);
        }
    }

    /**
     * Reads the client's lines; the gateway's usage was measured over all repeats of the path, so every repeat gets
     * that average.
     */
    private void parse(final String path, final String output, final BenchmarkGatewayProcess.Usage usage) {
        Map<String, Double> repeat = null;
        for (final String line : output.lines().toList()) {
            final String[] parts = line.split(" ");
            if ("REPEAT".equals(parts[0])) {
                if (repeat != null) {
                    collect(path, repeat, usage);
                }
                repeat = new LinkedHashMap<>();
            } else if ("RESULT".equals(parts[0]) && repeat != null) {
                repeat.put(parts[1], Double.valueOf(parts[2]));
            }
        }
        if (repeat != null) {
            collect(path, repeat, usage);
        }
    }

    private void collect(final String path, final Map<String, Double> metrics,
            final BenchmarkGatewayProcess.Usage usage) {
        final Map<String, List<Double>> values = this.results.computeIfAbsent(path, _ -> new LinkedHashMap<>());
        metrics.forEach((metric, value) -> values.computeIfAbsent(metric, _ -> new ArrayList<>()).add(value));
        values.computeIfAbsent(GATEWAY_CORES, _ -> new ArrayList<>()).add(usage.cores());
        values.computeIfAbsent(GATEWAY_HEAP, _ -> new ArrayList<>()).add(usage.heapMib());
    }

    private static List<String> environment() throws SQLException {
        final List<String> lines = new ArrayList<>();
        lines.add("Java " + Runtime.version() + " (clients and gateway, gateway heap 1 GiB), "
                + System.getProperty("os.name") + " " + System.getProperty("os.version") + " "
                + System.getProperty("os.arch") + ", " + Runtime.getRuntime().availableProcessors() + " cores");
        try (Connection connection = DriverManager.getConnection(SharedTestDatabase.verifiedJdbcUrl(),
                SharedTestDatabase.container().getUsername(), SharedTestDatabase.container().getPassword());
                Statement statement = connection.createStatement();
                ResultSet rows = statement.executeQuery("SELECT version()")) {
            rows.next();
            lines.add(rows.getString(1) + " (" + SharedTestDatabase.IMAGE + ", the shared test container, defaults)");
            lines.add("PostgreSQL JDBC driver " + connection.getMetaData().getDriverVersion());
        }
        lines.add("ddc-jdbc " + io.github.skyglass.ddc.jdbc.DdcDriver.VERSION + "; psycopg (python:3.12-slim, latest "
                + "psycopg[binary]); pgx v5 latest (golang:1.25); Traefik v3 with TLS passed through");
        return lines;
    }

    private static byte[] resource(final String name) throws IOException {
        try (InputStream stream = DdcJdbcBenchmarkIT.class.getResourceAsStream(RESOURCES + name)) {
            if (stream == null) {
                throw new IllegalStateException("Missing resource " + name);
            }
            return stream.readAllBytes();
        }
    }
}
