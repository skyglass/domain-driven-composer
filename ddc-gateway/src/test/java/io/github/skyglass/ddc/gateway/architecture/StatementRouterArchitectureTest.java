package io.github.skyglass.ddc.gateway.architecture;

import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.noClasses;

import java.util.Optional;

import org.junit.jupiter.api.Test;

import io.github.skyglass.ddc.gateway.intake.domain.Route;
import io.github.skyglass.ddc.gateway.intake.domain.RouteDecision;
import io.github.skyglass.ddc.gateway.intake.domain.StatementRouterDomainService;

/**
 * One statement router decides every route (ADR-177): no class but {@link StatementRouterDomainService} creates a
 * {@link RouteDecision}, so no path decides a route on its own.
 */
class StatementRouterArchitectureTest {

    // [utest -> dsn~one-statement-router-decides-every-route~1]
    @Test
    void onlyTheStatementRouterDecidesARoute() {
        noClasses().that().doNotBelongToAnyOf(StatementRouterDomainService.class, RouteDecision.class).should()
                .callConstructor(RouteDecision.class, Route.class, Optional.class, Optional.class)
                .orShould().callMethod(RouteDecision.class, "passThrough", String.class)
                .orShould().callMethod(RouteDecision.class, "refused", Route.class, Optional.class, String.class)
                .because("ADR-177: one statement router decides every route").check(ProductionClasses.ALL);
    }
}
