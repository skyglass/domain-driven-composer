package net.skycomposer.sgc.gateway.intake.application.service;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;

import org.junit.jupiter.api.Test;

import net.skycomposer.sgc.database.spi.RelationName;
import net.skycomposer.sgc.database.spi.StatementAnalysis;
import net.skycomposer.sgc.database.spi.StatementKind;
import net.skycomposer.sgc.gateway.intake.domain.Route;
import net.skycomposer.sgc.gateway.intake.domain.RouteDecision;
import net.skycomposer.sgc.gateway.intake.domain.SchemaConfiguration;
import net.skycomposer.sgc.gateway.intake.domain.SchemaMode;

class StatementRouteResolverUseCaseTest {
    private final InMemorySchemaConfigurations configurations = new InMemorySchemaConfigurations();
    private final List<String> counted = new ArrayList<>();

    private final StatementRouteResolverUseCase resolver = new StatementRouteResolverUseCase(
            sql -> new StatementAnalysis(StatementKind.WRITE, Set.of(RelationName.of("accounts", "account"),
                    RelationName.of(null, "ledger"))),
            this.configurations, (route, schemas) -> schemas.forEach(schema -> this.counted.add(route + " " + schema)),
            "reference");

    @Test
    void itReadsTheConfigurationsOfTheNamedSchemasOnceAndCountsTheRoutePerSchema() {
        this.configurations.save(new SchemaConfiguration("accounts", SchemaMode.PASS_THROUGH, "bank"), "dba");
        this.configurations.save(new SchemaConfiguration("public", SchemaMode.PASS_THROUGH, "bank"), "dba");

        final RouteDecision decision = this.resolver.resolve("any statement", "public");

        assertThat(decision.route()).isEqualTo(Route.PASS_THROUGH);
        assertThat(decision.reference()).contains("bank");
        assertThat(this.configurations.lookedUp).containsExactly(Set.of("accounts", "public"));
        assertThat(this.counted).containsExactly("PASS_THROUGH accounts", "PASS_THROUGH public");
    }

    @Test
    void aRefusalIsCountedUnderItsRoute() {
        this.configurations.save(new SchemaConfiguration("accounts", SchemaMode.REPLICABLE, "reference"), "dba");

        final RouteDecision decision = this.resolver.resolve("any statement", "public");

        assertThat(decision.isRefused()).isTrue();
        assertThat(this.counted).containsExactly("REPLICATE accounts", "REPLICATE public");
    }

    @Test
    void anAsynchronousMarkerTakesTheBufferRouteWithoutARefusal() {
        final RouteDecision decision = this.resolver.resolve("/* sgc: async */ any statement", "public");

        assertThat(decision.isRefused()).isFalse();
        assertThat(this.counted).containsExactly("BUFFER accounts", "BUFFER public");
    }
}
