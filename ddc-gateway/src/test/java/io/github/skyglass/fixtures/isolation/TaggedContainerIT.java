package io.github.skyglass.fixtures.isolation;

import org.junit.jupiter.api.Disabled;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.testcontainers.containers.GenericContainer;

/** Starts a container of its own and carries the tag of its group, as ADR-35 requires. */
@Tag("ReverseProxy")
@Disabled("a fixture of IntegrationTestIsolationArchitectureTest, never run")
class TaggedContainerIT {
    @Test
    void startsAContainer() {
        try (GenericContainer<?> container = new GenericContainer<>("traefik:v3")) {
            container.getDockerImageName();
        }
    }
}
