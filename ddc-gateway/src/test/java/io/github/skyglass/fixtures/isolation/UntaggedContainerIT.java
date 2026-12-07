package io.github.skyglass.fixtures.isolation;

import org.junit.jupiter.api.Disabled;
import org.junit.jupiter.api.Test;
import org.testcontainers.containers.GenericContainer;

/** Starts a container of its own without the tag of its group, which ADR-35 forbids. */
@Disabled("a fixture of IntegrationTestIsolationArchitectureTest, never run")
class UntaggedContainerIT {
    @Test
    void startsAContainer() {
        try (GenericContainer<?> container = new GenericContainer<>("traefik:v3")) {
            container.getDockerImageName();
        }
    }
}
