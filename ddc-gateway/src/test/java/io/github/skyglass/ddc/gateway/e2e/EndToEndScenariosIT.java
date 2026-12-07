package io.github.skyglass.ddc.gateway.e2e;

import static org.assertj.core.api.Assertions.fail;

import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

/**
 * One test per persona scenario of {@code doc/end_to_end_testing_scenarios.md} (ADR-31,
 * `maintain-end-to-end-scenarios`). A scenario that is not implemented yet is tagged {@code pending}, which every build
 * leaves out, and fails, so it can never pass by accident.
 */
class EndToEndScenariosIT {

    /**
     * E2E-1: the nine steps of OS-1 with Rewind Bank, among them the Java client {@code ddc-jdbc} writing over WebSocket
     * with its Keycloak token under its own PostgreSQL role, and a read-only role refused by PostgreSQL.
     */
    @Tag("pending")
    @Test
    @EndToEndScenario(value = "E2E-1", madeRunnableBy = "run-the-first-orientation-scenario-with-rewind-bank")
    void theFirstEventReachesEveryDatabase() {
        fail("E2E-1 is pending until run-the-first-orientation-scenario-with-rewind-bank");
    }

    /** E2E-2: the most advanced subscriber becomes the reference while the reference is down. */
    @Tag("pending")
    @Test
    @EndToEndScenario(value = "E2E-2", madeRunnableBy = "promote-a-subscriber-when-the-reference-is-down")
    void surviveAnOutageOfTheReferenceDatabase() {
        fail("E2E-2 is pending until promote-a-subscriber-when-the-reference-is-down");
    }
}
