package io.github.skyglass.ddc.gateway.operations;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.net.URI;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.ArrayList;
import java.util.Base64;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.CompletableFuture;
import java.util.stream.Collectors;

import org.awaitility.Awaitility;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.MethodOrderer;
import org.junit.jupiter.api.Order;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestMethodOrder;

import io.github.skyglass.ddc.gateway.GatewayProcess;
import io.github.skyglass.ddc.gateway.TestConfigurationDatabase;
import io.github.skyglass.ddc.gateway.TestProtocolConnector;
import io.github.skyglass.ddc.testsupport.TestCertificateAuthority;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

/**
 * Three gateway instances, each in a JVM of its own, as one instance group with mutual TLS (ADR-196): they elect one
 * leader that every instance's readiness shows, and elect another when the leader's JVM is killed.
 */
@Tag("Slow")
@TestMethodOrder(MethodOrderer.OrderAnnotation.class)
class RaftGroupIT {
    private static final Path DIRECTORY = Path.of("target", "raft-group-it");
    private static final ObjectMapper JSON = new ObjectMapper();
    private static final Map<String, GatewayProcess> INSTANCES = new LinkedHashMap<>();
    private static String leader;
    private static long term;

    @BeforeAll
    static void start() throws IOException {
        Files.createDirectories(DIRECTORY);
        final TestCertificateAuthority authority = TestCertificateAuthority.instances();
        final Path keystore = DIRECTORY.resolve("keystore.b64").toAbsolutePath();
        Files.writeString(keystore, Base64.getMimeEncoder().encodeToString(Files.readAllBytes(authority.serverKeystore())));
        final Path password = DIRECTORY.resolve("keystore-password").toAbsolutePath();
        Files.writeString(password, authority.keystorePassword());
        final List<String> ids = List.of("gw-1", "gw-2", "gw-3");
        final Map<String, Integer> ports = new LinkedHashMap<>();
        ids.forEach(id -> ports.put(id, TestProtocolConnector.freePort()));
        final String peers = ids.stream().map(id -> id + "@localhost:" + ports.get(id))
                .collect(Collectors.joining(","));
        final List<CompletableFuture<Void>> starts = new ArrayList<>();
        for (final String id : ids) {
            starts.add(CompletableFuture.runAsync(() -> {
                try {
                    final GatewayProcess instance = GatewayProcess.start(registry -> {
                        TestConfigurationDatabase.register(registry);
                        registry.add("ddc.gateway.instance-group.instance-id", () -> id);
                        registry.add("ddc.gateway.instance-group.peers", () -> peers);
                        registry.add("ddc.gateway.instance-group.host", () -> "localhost");
                        registry.add("ddc.gateway.instance-group.port", () -> ports.get(id));
                        registry.add("ddc.gateway.instance-group.directory",
                                () -> DIRECTORY.resolve(id).toAbsolutePath());
                        registry.add("ddc.gateway.instance-group.election-timeout", () -> "500ms");
                        registry.add("ddc.gateway.instance-group.keystore", () -> "file:" + keystore);
                        registry.add("ddc.gateway.instance-group.keystore-password", () -> "file:" + password);
                        registry.add("ddc.gateway.instance-group.trusted-certificates",
                                () -> "file:" + authority.caCertificate().toAbsolutePath());
                    }, List.of("-Xmx384m", "--enable-native-access=ALL-UNNAMED", "--sun-misc-unsafe-memory-access=allow"),
                            DIRECTORY.resolve(id + ".log"));
                    synchronized (INSTANCES) {
                        INSTANCES.put(id, instance);
                    }
                } catch (final IOException exception) {
                    throw new UncheckedIOException(exception);
                }
            }));
        }
        starts.forEach(CompletableFuture::join);
    }

    @AfterAll
    static void stop() {
        INSTANCES.values().forEach(GatewayProcess::close);
    }

    // [itest -> dsn~raft-groups-coordinate-the-gateway~1]
    @Order(1)
    @Test
    void everyInstanceShowsTheSameLeaderInItsReadiness() {
        Awaitility.await("one leader").atMost(Duration.ofSeconds(30)).until(() -> agreedLeader().isPresent());
        leader = agreedLeader().orElseThrow();
        term = group(INSTANCES.get(leader)).path("details").path("term").asLong();
        for (final GatewayProcess instance : INSTANCES.values()) {
            final JsonNode group = group(instance);
            assertThat(group.path("status").asString()).isEqualTo("UP");
            assertThat(group.path("details").path("peers")).hasToString("[\"gw-1\",\"gw-2\",\"gw-3\"]");
        }
    }

    // [itest -> dsn~raft-groups-coordinate-the-gateway~1]
    @Order(2)
    @Test
    void theOthersElectAnotherLeaderWhenTheLeadersJvmIsKilled() {
        INSTANCES.remove(leader).kill();
        Awaitility.await("another leader").atMost(Duration.ofSeconds(10))
                .until(() -> agreedLeader().filter(next -> !next.equals(leader)).isPresent());
        final String next = agreedLeader().orElseThrow();
        assertThat(group(INSTANCES.get(next)).path("details").path("term").asLong()).isGreaterThan(term);
    }

    private static Optional<String> agreedLeader() {
        final List<String> leaders = INSTANCES.values().stream()
                .map(instance -> group(instance).path("details").path("leader").asString("")).distinct().toList();
        return leaders.size() == 1 && !leaders.getFirst().isEmpty() ? Optional.of(leaders.getFirst())
                : Optional.empty();
    }

    private static JsonNode group(final GatewayProcess instance) {
        try {
            final HttpResponse<String> response = instance.http().send(
                    HttpRequest.newBuilder(URI.create(instance.base() + "/actuator/health/readiness"))
                            .timeout(Duration.ofSeconds(2)).build(), HttpResponse.BodyHandlers.ofString());
            return JSON.readTree(response.body()).path("components").path("instanceGroup");
        } catch (final IOException exception) {
            throw new UncheckedIOException(exception);
        } catch (final InterruptedException exception) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException(exception);
        }
    }
}
