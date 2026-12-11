package io.github.skyglass.ddc.gateway;

import java.util.ArrayList;
import java.util.List;

import org.testcontainers.containers.GenericContainer;
import org.testcontainers.containers.wait.strategy.Wait;
import org.testcontainers.images.builder.Transferable;

import io.github.skyglass.ddc.testsupport.SharedTestDatabase;
import io.github.skyglass.ddc.testsupport.TestNetwork;

/**
 * Traefik with a protocol's own TCP entry point, the PostgreSQL protocol's by default, in front of a gateway instance that runs in the test JVM
 * (ADR-181): a TCP router that matches every connection ({@code HostSNI(`*`)}) and passes its bytes, TLS included, to
 * the instance's protocol connector, so an {@code SSLRequest} and direct TLS both reach the connector unopened. On the
 * shared test network the entry point is reached as {@value #NETWORK_ALIAS}, a name the test certificates carry.
 */
public final class TraefikTcpEntryPoint implements AutoCloseable {
    /** The entry point's name on the shared test network. */
    public static final String NETWORK_ALIAS = "ddc-gateway";
    /** The entry point's port inside the network. */
    public static final int PORT = 5432;
    private static final String IMAGE = "traefik:v3";
    private static final String DOCKER_HOST = "host.docker.internal";

    private final GenericContainer<?> traefik;

    private final int port;

    /** @param connectorPort the port of the instance's protocol connector on this machine */
    public TraefikTcpEntryPoint(final int connectorPort) {
        this("postgresql", PORT, connectorPort);
    }

    /**
     * @param entryPoint    the entry point's name, such as {@code postgresql} or {@code websocket}
     * @param port          the entry point's port inside the network
     * @param connectorPort the port of the instance's connector on this machine
     */
    public TraefikTcpEntryPoint(final String entryPoint, final int port, final int connectorPort) {
        this(List.of(new EntryPoint(entryPoint, port, connectorPort)));
    }

    /**
     * One Traefik with several entry points, such as the PostgreSQL protocol's and the WebSocket protocol's, so that
     * the name {@value #NETWORK_ALIAS} on the shared network means one container.
     *
     * @param entryPoints the entry points, the first of which {@link #port()} answers for
     */
    public TraefikTcpEntryPoint(final List<EntryPoint> entryPoints) {
        this(entryPoints, false);
    }

    /**
     * @param entryPoints the entry points, the first of which {@link #port()} answers for
     * @param direct      whether Traefik reaches this machine through the Docker host's gateway, as a deployed Traefik
     *                    reaches its instances, instead of through the tunnel of Testcontainers' exposed host ports,
     *                    which stalls large answers; a benchmark needs it, and the host must accept the connections
     */
    @SuppressWarnings("resource") // closed by close()
    public TraefikTcpEntryPoint(final List<EntryPoint> entryPoints, final boolean direct) {
        this.port = entryPoints.getFirst().port();
        if (!direct) {
            SharedTestDatabase.exposeHostPorts(entryPoints.stream().flatMap(entryPoint -> entryPoint.connectorPorts()
                    .stream()).mapToInt(Integer::intValue).toArray());
        }
        final String host = direct ? DOCKER_HOST : "host.testcontainers.internal";
        final StringBuilder routes = new StringBuilder("tcp:\n  routers:\n");
        final StringBuilder services = new StringBuilder("  services:\n");
        final List<String> command = new ArrayList<>();
        for (final EntryPoint entryPoint : entryPoints) {
            routes.append("""
                        %1$s:
                          entryPoints: [%1$s]
                          rule: "HostSNI(`*`)"
                          service: %1$s
                    """.formatted(entryPoint.name()));
            services.append("""
                        %1$s:
                          loadBalancer:
                            servers:
                    """.formatted(entryPoint.name()));
            for (final int connectorPort : entryPoint.connectorPorts()) {
                services.append("""
                                  - address: "%s:%d"
                        """.formatted(host, connectorPort));
            }
            if (entryPoint.connectorPorts().size() > 1) {
                // Takes an instance that stopped or drains out of rotation, as a deployment's health check does (ADR-133).
                services.append("""
                                healthCheck:
                                  interval: "500ms"
                                  timeout: "500ms"
                        """);
            }
            command.add("--entryPoints." + entryPoint.name() + ".address=:" + entryPoint.port());
        }
        command.addAll(List.of("--entryPoints.ping.address=:8082", "--ping.entryPoint=ping",
                "--providers.file.filename=/etc/traefik/dynamic.yml"));
        final List<Integer> exposed = new ArrayList<>(entryPoints.stream().map(EntryPoint::port).toList());
        exposed.add(8082);
        this.traefik = new GenericContainer<>(IMAGE)
                .withNetwork(TestNetwork.shared())
                .withNetworkAliases(NETWORK_ALIAS)
                .withCopyToContainer(Transferable.of(routes.toString() + services), "/etc/traefik/dynamic.yml")
                .withCommand(command.toArray(String[]::new))
                .withExposedPorts(exposed.toArray(Integer[]::new))
                .waitingFor(Wait.forHttp("/ping").forPort(8082));
        if (direct) {
            this.traefik.withExtraHost(DOCKER_HOST, "host-gateway");
        }
        this.traefik.start();
    }

    /**
     * @param name           the entry point's name, such as {@code postgresql} or {@code websocket}
     * @param port           its port inside the network
     * @param connectorPorts the ports of the instances' connectors on this machine; with several, Traefik checks their
     *                       health every 500 ms and balances the connections over the healthy ones
     */
    public record EntryPoint(String name, int port, List<Integer> connectorPorts) {
        /**
         * @param name          the entry point's name
         * @param port          its port inside the network
         * @param connectorPort the port of the one instance's connector on this machine
         */
        public EntryPoint(final String name, final int port, final int connectorPort) {
            this(name, port, List.of(connectorPort));
        }
    }

    /**
     * @param inner an entry point's port inside the network
     * @return that port as this machine reaches it on {@code localhost}
     */
    public int port(final int inner) {
        return this.traefik.getMappedPort(inner);
    }

    /** @return the entry point's port as this machine reaches it on {@code localhost} */
    public int port() {
        return this.traefik.getMappedPort(this.port);
    }

    @Override
    public void close() {
        this.traefik.close();
    }
}
