package io.github.skyglass.ddc.gateway;

import org.junit.jupiter.api.Test;
import org.springframework.modulith.core.ApplicationModules;

/**
 * Verifies the boundaries of the Spring Modulith application modules (ADR-4).
 */
class ModularityTest {
    private static final ApplicationModules MODULES = ApplicationModules.of(GatewayApplication.class);

    // [utest -> dsn~spring-modulith-application-modules~1]
    @Test
    void modulesRespectTheirBoundaries() {
        MODULES.verify();
    }
}
