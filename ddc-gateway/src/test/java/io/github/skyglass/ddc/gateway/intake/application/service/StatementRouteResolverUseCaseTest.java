package io.github.skyglass.ddc.gateway.intake.application.service;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

import org.junit.jupiter.api.Test;

import io.github.skyglass.ddc.database.spi.RelationName;
import io.github.skyglass.ddc.database.spi.StatementAnalysis;
import io.github.skyglass.ddc.database.spi.StatementKind;
import io.github.skyglass.ddc.gateway.intake.application.port.SchemaConfigurations;
import io.github.skyglass.ddc.gateway.intake.domain.Route;
import io.github.skyglass.ddc.gateway.intake.domain.RouteDecision;
import io.github.skyglass.ddc.gateway.intake.domain.SchemaConfiguration;
import io.github.skyglass.ddc.gateway.intake.domain.SchemaMode;

class StatementRouteResolverUseCaseTest {
    private final Map<String, SchemaConfiguration> stored = new HashMap<>();
    private final List<Set<String>> lookedUp = new ArrayList<>();
    private final List<String> counted = new ArrayList<>();

    private final SchemaConfigurations configurations = new SchemaConfigurations() {
        @Override
        public Map<String, SchemaConfiguration> find(final Set<String> schemas) {
            StatementRouteResolverUseCaseTest.this.lookedUp.add(schemas);
            final Map<String, SchemaConfiguration> found = new HashMap<>(StatementRouteResolverUseCaseTest.this.stored);
            found.keySet().retainAll(schemas);
            return found;
        }

        @Override
        public void save(final SchemaConfiguration configuration, final String changedBy) {
            StatementRouteResolverUseCaseTest.this.stored.put(configuration.schema(), configuration);
        }
    };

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
        assertThat(this.lookedUp).containsExactly(Set.of("accounts", "public"));
        assertThat(this.counted).containsExactly("PASS_THROUGH accounts", "PASS_THROUGH public");
    }

    @Test
    void aRefusalIsCountedUnderItsRoute() {
        this.configurations.save(new SchemaConfiguration("accounts", SchemaMode.BUFFERED, "reference"), "dba");

        final RouteDecision decision = this.resolver.resolve("any statement", "public");

        assertThat(decision.isRefused()).isTrue();
        assertThat(this.counted).containsExactly("BUFFER accounts", "BUFFER public");
    }
}
