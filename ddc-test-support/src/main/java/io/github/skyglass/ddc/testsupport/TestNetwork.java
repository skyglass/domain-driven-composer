package io.github.skyglass.ddc.testsupport;

import java.util.Optional;

import org.testcontainers.DockerClientFactory;
import org.testcontainers.containers.Network;

import com.github.dockerjava.api.DockerClient;
import com.github.dockerjava.api.exception.ConflictException;

/**
 * The one Docker network of all test containers (ADR-35): the shared PostgreSQL, Keycloak, Vault, Traefik, and later
 * the gateway's own image reach each other by name on it. It has a fixed name, is created once, and is never removed,
 * so a reused container stays on it across modules and runs.
 */
public final class TestNetwork {

    /** The network's name. */
    public static final String NAME = "ddc_test_network";

    private TestNetwork() {
    }

    /** @return the shared network, created if it does not exist yet */
    public static Network shared() {
        return Holder.NETWORK;
    }

    private static final class Holder {
        private static final Network NETWORK = new Network() {
            private final String id = existingOrCreated(NAME);

            @Override
            public String getId() {
                return this.id;
            }

            @Override
            public void close() {
                // The network outlives every test, so reused containers keep it.
            }
        };
    }

    /**
     * Two test JVMs that start at the same moment may both find no network: Docker refuses the second one's create with
     * a conflict, because the name is taken, and that JVM then uses the network the other one created.
     *
     * @param name the network's name
     * @return its ID
     */
    // [impl -> dsn~shared-test-database-container~1]
    static String existingOrCreated(final String name) {
        final DockerClient docker = DockerClientFactory.instance().client();
        return existing(docker, name).orElseGet(() -> {
            try {
                return docker.createNetworkCmd().withName(name).exec().getId();
            } catch (final ConflictException exception) {
                return existing(docker, name).orElseThrow(() -> exception);
            }
        });
    }

    private static Optional<String> existing(final DockerClient docker, final String name) {
        return docker.listNetworksCmd().withNameFilter(name).exec().stream()
                .filter(candidate -> name.equals(candidate.getName())).findFirst()
                .map(com.github.dockerjava.api.model.Network::getId);
    }
}
