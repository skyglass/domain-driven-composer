package io.github.skyglass.ddc.gateway.bdd.statementintake.routeeachstatementbyitsschemasconfiguration.statementrouteresolver;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import org.springframework.jdbc.core.simple.JdbcClient;

import io.github.skyglass.ddc.gateway.bdd.statementintake.TellerDatabase;
import io.github.skyglass.ddc.gateway.intake.application.port.SchemaConfigurations;
import io.github.skyglass.ddc.gateway.intake.application.service.StatementRouteResolverUseCase;
import io.github.skyglass.ddc.gateway.intake.domain.RouteDecision;
import io.github.skyglass.ddc.gateway.intake.domain.SchemaConfiguration;
import io.github.skyglass.ddc.gateway.intake.domain.SchemaMode;
import io.micrometer.core.instrument.Counter;
import io.micrometer.core.instrument.MeterRegistry;

/**
 * The DBA's schema configurations and a session's statements for {@code statement-route-resolver}, on the shared
 * configuration database; it removes the configurations it wrote, with their audit.
 */
final class StatementRouteResolverUseCaseFixture {
    private static final String COUNTER = "ddc.gateway.statement.route";

    private final StatementRouteResolverUseCase resolver;
    private final SchemaConfigurations configurations;
    private final MeterRegistry registry;
    private final JdbcClient jdbc;
    private final Set<String> configured = new HashSet<>();
    private final TellerDatabase teller = new TellerDatabase();
    private boolean declaredWithSql;
    private Map<List<String>, Double> countsBefore = Map.of();

    StatementRouteResolverUseCaseFixture(final StatementRouteResolverUseCase resolver,
            final SchemaConfigurations configurations, final MeterRegistry registry, final JdbcClient jdbc) {
        this.resolver = resolver;
        this.configurations = configurations;
        this.registry = registry;
        this.jdbc = jdbc;
    }

    void configure(final String schema, final String mode, final String reference) {
        this.configured.add(schema);
        this.configurations.save(new SchemaConfiguration(schema, SchemaMode.valueOf(mode), reference), "dba");
    }

    /**
     * Declares a schema as the DBA does, with SQL through the gateway, instead of the Background's configuration row of
     * the same schema: the declaration takes the login's reference.
     *
     * @param reference the reference the DBA's login names
     * @param schema    the schema the statement declares
     * @param sql       the {@code CREATE GATEWAY SCHEMA} statement
     */
    void declare(final String reference, final String schema, final String sql) {
        assertThat(sql).contains("GATEWAY SCHEMA " + schema);
        this.jdbc.sql("DELETE FROM ddc.ddc_gateway_schema WHERE schema_name = :schema").param("schema", schema).update();
        this.configured.add(schema);
        this.declaredWithSql = true;
        this.teller.throughTheGatewayAsDba(reference, sql);
    }

    RouteDecision route(final String sql, final String sessionSchema) {
        this.countsBefore = counts();
        return this.resolver.resolve(sql, sessionSchema);
    }

    double countSinceLastRoute(final String route, final String schema) {
        return counts().getOrDefault(List.of(route, schema), 0.0)
                - this.countsBefore.getOrDefault(List.of(route, schema), 0.0);
    }

    List<String> auditOf(final String schema) {
        return this.jdbc.sql("""
                SELECT coalesce(mode_before, '-') || ' -> ' || mode_after FROM ddc.ddc_gateway_schema_audit
                WHERE schema_name = :schema ORDER BY id""").param("schema", schema).query(String.class).list();
    }

    void removeConfigurations() {
        if (!this.configured.isEmpty()) {
            this.jdbc.sql("DELETE FROM ddc.ddc_gateway_schema WHERE schema_name IN (:schemas)")
                    .param("schemas", this.configured).update();
            this.jdbc.sql("DELETE FROM ddc.ddc_gateway_schema_audit WHERE schema_name IN (:schemas)")
                    .param("schemas", this.configured).update();
            this.configured.clear();
        }
        if (this.declaredWithSql) {
            this.teller.dropAll();
            this.declaredWithSql = false;
        }
    }

    private Map<List<String>, Double> counts() {
        final Map<List<String>, Double> counts = new HashMap<>();
        for (final Counter counter : this.registry.find(COUNTER).counters()) {
            counts.put(List.of(counter.getId().getTag("route"), counter.getId().getTag("schema")), counter.count());
        }
        return counts;
    }
}
