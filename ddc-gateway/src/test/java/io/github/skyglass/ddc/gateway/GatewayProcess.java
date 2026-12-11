package io.github.skyglass.ddc.gateway;

import java.io.IOException;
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
import java.util.concurrent.TimeUnit;
import java.util.function.Consumer;
import java.util.function.Supplier;

import org.awaitility.Awaitility;
import org.springframework.test.context.DynamicPropertyRegistry;

/**
 * A gateway instance in a JVM of its own, started from the test class path with the properties the test fixtures
 * register, for a test that needs a second instance beside the one of its Spring context, or a gateway apart from its
 * clients.
 */
public final class GatewayProcess implements AutoCloseable {
    private static final Duration START_TIMEOUT = Duration.ofMinutes(3);

    private final Process process;
    private final int serverPort;
    private final HttpClient http = HttpClient.newHttpClient();

    private GatewayProcess(final Process process, final int serverPort) {
        this.process = process;
        this.serverPort = serverPort;
    }

    /**
     * @param properties registers the instance's properties, such as the fixtures' and its ports
     * @param jvmOptions options of its JVM, such as its heap
     * @param log        the file that gets the instance's own log
     * @return the started instance, ready for clients
     * @throws IOException if the JVM cannot start
     */
    public static GatewayProcess start(final Consumer<DynamicPropertyRegistry> properties,
            final List<String> jvmOptions, final Path log) throws IOException {
        final Map<String, Supplier<Object>> registered = new LinkedHashMap<>();
        final DynamicPropertyRegistry registry = registered::put;
        properties.accept(registry);
        final int serverPort = TestProtocolConnector.freePort();
        registry.add("server.port", () -> serverPort);
        final List<String> command = new ArrayList<>();
        command.add(Path.of(System.getProperty("java.home"), "bin", "java").toString());
        command.addAll(jvmOptions);
        command.addAll(List.of("-cp", System.getProperty("java.class.path"), GatewayApplication.class.getName()));
        registered.forEach((name, value) -> command.add("--" + name + "=" + value.get()));
        Files.createDirectories(log.toAbsolutePath().getParent());
        final Process process = new ProcessBuilder(command).redirectErrorStream(true).redirectOutput(log.toFile())
                .start();
        final GatewayProcess gateway = new GatewayProcess(process, serverPort);
        gateway.awaitReady(log);
        return gateway;
    }

    private void awaitReady(final Path log) {
        Awaitility.await("the gateway's readiness").atMost(START_TIMEOUT).pollInterval(Duration.ofMillis(500))
                .ignoreExceptionsInstanceOf(IOException.class).until(() -> {
                    if (!this.process.isAlive()) {
                        close();
                        throw new IllegalStateException("The gateway's JVM ended with " + this.process.exitValue()
                                + "; see " + log);
                    }
                    return this.http.send(HttpRequest.newBuilder(URI.create(base() + "/actuator/health/readiness"))
                            .timeout(Duration.ofSeconds(2)).build(), HttpResponse.BodyHandlers.discarding())
                            .statusCode() == 200;
                });
    }

    /** @return the address of the instance's HTTP server, such as {@code http://localhost:8080} */
    public String base() {
        return "http://localhost:" + this.serverPort;
    }

    /** @return the client the instance's HTTP server is asked with */
    public HttpClient http() {
        return this.http;
    }

    /** Ends the instance at once, as a crash would, without a drain. */
    public void kill() {
        this.process.destroyForcibly();
        try {
            this.process.waitFor(30, TimeUnit.SECONDS);
        } catch (final InterruptedException _) {
            Thread.currentThread().interrupt();
        }
    }

    /** Stops the instance as a shutdown does, and waits for it. */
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
