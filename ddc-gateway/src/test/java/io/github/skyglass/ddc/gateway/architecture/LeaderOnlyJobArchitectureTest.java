package io.github.skyglass.ddc.gateway.architecture;

import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.noMethods;

import org.junit.jupiter.api.Test;
import org.springframework.scheduling.annotation.Scheduled;

/** ADR-196: the instance group's leadership, rather than Spring scheduling, owns recurring work. */
class LeaderOnlyJobArchitectureTest {
    // [utest -> dsn~raft-groups-coordinate-the-gateway~1]
    @Test
    void productionCodeUsesNoSpringScheduledMethods() {
        noMethods().should().beAnnotatedWith(Scheduled.class)
                .because("ADR-196: leader-only work starts and stops with the instance group's leadership")
                .check(ProductionClasses.ALL);
    }
}
