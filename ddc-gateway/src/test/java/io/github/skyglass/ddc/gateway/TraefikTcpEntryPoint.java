package io.github.skyglass.ddc.gateway;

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
    @SuppressWarnings("resource") // closed by close()
    public TraefikTcpEntryPoint(final String entryPoint, final int port, final int connectorPort) {
        this.port = port;
        SharedTestDatabase.exposeHostPorts(connectorPort);
        this.traefik = new GenericContainer<>(IMAGE)
                .withNetwork(TestNetwork.shared())
                .withNetworkAliases(NETWORK_ALIAS)
                .withCopyToContainer(Transferable.of("""
                        tcp:
                          routers:
                            %1$s:
                              entryPoints: [%1$s]
                              rule: "HostSNI(`*`)"
                              service: gateway
                          services:
                            gateway:
                              loadBalancer:
                                servers:
                                  - address: "host.testcontainers.internal:%2$d"
                        """.formatted(entryPoint, connectorPort)), "/etc/traefik/dynamic.yml")
                .withCommand("--entryPoints." + entryPoint + ".address=:" + port, "--entryPoints.ping.address=:8082",
                        "--ping.entryPoint=ping", "--providers.file.filename=/etc/traefik/dynamic.yml")
                .withExposedPorts(port, 8082)
                .waitingFor(Wait.forHttp("/ping").forPort(8082));
        this.traefik.start();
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
