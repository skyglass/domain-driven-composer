package io.github.skyglass.ddc.gateway.study;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;
import java.util.function.Supplier;

import org.awaitility.Awaitility;
import org.springframework.test.context.DynamicPropertyRegistry;

import io.github.skyglass.ddc.gateway.GatewayApplication;
import io.github.skyglass.ddc.gateway.TestConfigurationDatabase;
import io.github.skyglass.ddc.gateway.TestProtocolConnector;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

/**
 * A gateway instance in a JVM of its own, started from the test class path with the properties the test fixtures
 * register, so that the benchmark reads the gateway's own CPU time and memory from its actuator (ADR-193), apart from
 * the clients that run in the test's JVM.
 */
final class BenchmarkGatewayProcess implements AutoCloseable {
    private static final Duration START_TIMEOUT = Duration.ofMinutes(3);
    private static final ObjectMapper JSON = new ObjectMapper();

    private final Process process;
    private final int serverPort;
    private final HttpClient http = HttpClient.newHttpClient();

    private BenchmarkGatewayProcess(final Process process, final int serverPort) {
        this.process = process;
        this.serverPort = serverPort;
    }

    /**
     * @param protocolPort  the PostgreSQL protocol's port
     * @param webSocketPort the WebSocket protocol's port
     * @param heap          the gateway's heap, such as {@code 1g}
     * @param log           the file that gets the gateway's own log
     * @return the started instance, ready for clients
     * @throws IOException if the JVM cannot start
     */
    static BenchmarkGatewayProcess start(final int protocolPort, final int webSocketPort, final String heap,
            final Path log) throws IOException {
        final Map<String, Supplier<Object>> properties = new LinkedHashMap<>();
        final DynamicPropertyRegistry registry = properties::put;
        TestConfigurationDatabase.register(registry);
        TestProtocolConnector.register(registry, protocolPort);
        final int serverPort = TestProtocolConnector.freePort();
        registry.add("ddc.gateway.ws.port", () -> webSocketPort);
        registry.add("server.port", () -> serverPort);
        registry.add("management.endpoints.web.exposure.include", () -> "health,metrics");
        registry.add("ddc.gateway.schema-configurations.refresh-interval", () -> "5s");
        final List<String> command = new ArrayList<>(List.of(
                Path.of(System.getProperty("java.home"), "bin", "java").toString(), "-Xms" + heap, "-Xmx" + heap));
        if (Boolean.getBoolean("benchmark.profile")) {
            command.add("-XX:StartFlightRecording=filename=" + log.resolveSibling("gateway.jfr").toAbsolutePath()
                    + ",settings=profile,dumponexit=true");
        }
        command.addAll(List.of("-cp", System.getProperty("java.class.path"), GatewayApplication.class.getName()));
        properties.forEach((name, value) -> command.add("--" + name + "=" + value.get()));
        Files.createDirectories(log.getParent());
        final Process process = new ProcessBuilder(command).redirectErrorStream(true)
                .redirectOutput(log.toFile()).start();
        final BenchmarkGatewayProcess gateway = new BenchmarkGatewayProcess(process, serverPort);
        gateway.awaitReady(log);
        return gateway;
    }

    private void awaitReady(final Path log) {
        Awaitility.await("the gateway's readiness").atMost(START_TIMEOUT).pollInterval(Duration.ofMillis(500))
                .ignoreExceptionsInstanceOf(IOException.class).until(() -> {
                    if (!this.process.isAlive()) {
                        throw new IllegalStateException("The gateway's JVM ended with " + this.process.exitValue()
                                + "; see " + log);
                    }
                    return this.http.send(HttpRequest.newBuilder(URI.create(base() + "/actuator/health/readiness"))
                            .timeout(Duration.ofSeconds(2)).build(), HttpResponse.BodyHandlers.discarding())
                            .statusCode() == 200;
                });
    }

    /** @return the CPU time the gateway's JVM has used so far, in seconds */
    double cpuSeconds() {
        final JsonNode metric = metric("process.cpu.time", "");
        final double value = metric.path("measurements").get(0).path("value").asDouble();
        return List.of("ns", "nanoseconds").contains(metric.path("baseUnit").asString()) ? value / 1e9 : value;
    }

    /** @return the heap the gateway uses now, in MiB */
    double heapMib() {
        return metric("jvm.memory.used", "?tag=area:heap").path("measurements").get(0).path("value").asDouble()
                / (1024 * 1024);
    }

    /**
     * Runs a client's work and measures what the gateway spent on it meanwhile.
     *
     * @param work the client's work
     * @return the gateway's CPU cores used on average, and its largest heap, sampled every 250 ms
     */
    Usage measure(final Runnable work) {
        final double cpuBefore = cpuSeconds();
        final long start = System.nanoTime();
        final double[] peak = { heapMib() };
        final ScheduledExecutorService sampler = Executors.newSingleThreadScheduledExecutor();
        sampler.scheduleAtFixedRate(() -> peak[0] = Math.max(peak[0], heapMib()), 250, 250, TimeUnit.MILLISECONDS);
        try {
            work.run();
        } finally {
            sampler.shutdownNow();
        }
        final double seconds = (System.nanoTime() - start) / 1e9;
        return new Usage((cpuSeconds() - cpuBefore) / seconds, Math.max(peak[0], heapMib()));
    }

    /**
     * @param cores   the gateway's CPU cores used on average
     * @param heapMib its largest heap in MiB
     */
    record Usage(double cores, double heapMib) {
    }

    private JsonNode metric(final String name, final String query) {
        try {
            return JSON.readTree(this.http.send(HttpRequest.newBuilder(URI.create(base() + "/actuator/metrics/" + name
                    + query)).build(), HttpResponse.BodyHandlers.ofString()).body());
        } catch (final IOException exception) {
            throw new UncheckedIOException(exception);
        } catch (final InterruptedException exception) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException(exception);
        }
    }

    private String base() {
        return "http://localhost:" + this.serverPort;
    }

    @Override
    public void close() {
        this.process.destroy();
        try {
            if (!this.process.waitFor(30, TimeUnit.SECONDS)) {
                this.process.destroyForcibly();
            }
        } catch (final InterruptedException _) {
            Thread.currentThread().interrupt();
            this.process.destroyForcibly();
        }
    }
}
