package net.skycomposer.sgc.gateway.bdd.statementintake.routeeachstatementbyitsschemasconfiguration.statementrouteresolver;

import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import org.springframework.jdbc.core.simple.JdbcClient;

import net.skycomposer.sgc.gateway.bdd.statementintake.TellerDatabase;
import net.skycomposer.sgc.gateway.intake.application.port.SchemaConfigurations;
import net.skycomposer.sgc.gateway.intake.application.service.StatementRouteResolverUseCase;
import net.skycomposer.sgc.gateway.intake.domain.RouteDecision;
import net.skycomposer.sgc.gateway.intake.domain.SchemaConfiguration;
import net.skycomposer.sgc.gateway.intake.domain.SchemaMode;
import io.micrometer.core.instrument.Counter;
import io.micrometer.core.instrument.MeterRegistry;

/**
 * The DBA's schema configurations and a session's statements for {@code statement-route-resolver}, on the shared
 * configuration database; it removes the configurations it wrote, with their audit.
 */
final class StatementRouteResolverUseCaseFixture {
    private static final String COUNTER = "sgc.gateway.statement.route";

    private final StatementRouteResolverUseCase resolver;
    private final SchemaConfigurations configurations;
    private final MeterRegistry registry;
    private final JdbcClient jdbc;
    private final Set<String> configured = new HashSet<>();
    private final TellerDatabase teller = new TellerDatabase();
    private boolean createdSchemas;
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
     * Creates schemas as the DBA does, without a declaration, instead of the Background's configuration rows of the
     * same schemas.
     *
     * @param schemas the schemas
     */
    void createWithoutDeclaration(final List<String> schemas) {
        schemas.forEach(this::removeConfiguration);
        this.createdSchemas = true;
        schemas.forEach(schema -> this.teller.createSchema(schema, false));
    }

    void removeConfiguration(final String schema) {
        this.configured.add(schema);
        this.configurations.save(new SchemaConfiguration(schema, SchemaMode.PASS_THROUGH, "bank"), "dba");
        this.configurations.removePassThroughDeclarations("dba");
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
                SELECT coalesce(mode_before, '-') || ' -> ' || mode_after FROM sgc.sgc_gateway_schema_audit
                WHERE schema_name = :schema ORDER BY id""").param("schema", schema).query(String.class).list();
    }

    void removeConfigurations() {
        if (!this.configured.isEmpty()) {
            this.jdbc.sql("DELETE FROM sgc.sgc_gateway_schema WHERE schema_name IN (:schemas)")
                    .param("schemas", this.configured).update();
            this.jdbc.sql("DELETE FROM sgc.sgc_gateway_schema_audit WHERE schema_name IN (:schemas)")
                    .param("schemas", this.configured).update();
            this.configured.clear();
        }
        if (this.createdSchemas) {
            this.teller.dropAll();
            this.createdSchemas = false;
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
