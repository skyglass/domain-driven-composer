package io.github.skyglass.ddc.gateway.study;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.net.URI;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;

import io.github.skyglass.ddc.gateway.GatewayProcess;
import io.github.skyglass.ddc.gateway.TestConfigurationDatabase;
import io.github.skyglass.ddc.gateway.TestProtocolConnector;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

/**
 * A gateway instance in a JVM of its own ({@link GatewayProcess}), so that the benchmark reads the gateway's own CPU
 * time and memory from its actuator (ADR-193), apart from the clients that run in the test's JVM.
 */
final class BenchmarkGatewayProcess implements AutoCloseable {
    private static final ObjectMapper JSON = new ObjectMapper();

    private final GatewayProcess gateway;

    private BenchmarkGatewayProcess(final GatewayProcess gateway) {
        this.gateway = gateway;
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
        final List<String> options = new ArrayList<>(List.of("-Xms" + heap, "-Xmx" + heap));
        if (Boolean.getBoolean("benchmark.profile")) {
            options.add("-XX:StartFlightRecording=filename=" + log.resolveSibling("gateway.jfr").toAbsolutePath()
                    + ",settings=profile,dumponexit=true");
        }
        return new BenchmarkGatewayProcess(GatewayProcess.start(registry -> {
            TestConfigurationDatabase.register(registry);
            TestProtocolConnector.register(registry, protocolPort);
            registry.add("ddc.gateway.ws.port", () -> webSocketPort);
            registry.add("management.endpoints.web.exposure.include", () -> "health,metrics");
            registry.add("ddc.gateway.schema-configurations.refresh-interval", () -> "5s");
        }, options, log));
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
            return JSON.readTree(this.gateway.http().send(HttpRequest.newBuilder(URI.create(this.gateway.base()
                    + "/actuator/metrics/" + name + query)).build(), HttpResponse.BodyHandlers.ofString()).body());
        } catch (final IOException exception) {
            throw new UncheckedIOException(exception);
        } catch (final InterruptedException exception) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException(exception);
        }
    }

    @Override
    public void close() {
        this.gateway.close();
    }
}
