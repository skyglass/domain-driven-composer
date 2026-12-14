package io.github.skyglass.ddc.gateway.intake.application.service;

import java.util.SortedSet;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import io.github.skyglass.ddc.database.spi.StatementAnalysis;
import io.github.skyglass.ddc.gateway.intake.application.port.RouteCounter;
import io.github.skyglass.ddc.gateway.intake.application.port.SchemaConfigurations;
import io.github.skyglass.ddc.gateway.intake.application.port.StatementGrammar;
import io.github.skyglass.ddc.gateway.intake.domain.RouteDecision;
import io.github.skyglass.ddc.gateway.intake.domain.StatementRouterDomainService;
import io.github.skyglass.ddc.gateway.intake.domain.WriteMode;
import io.github.skyglass.ddc.gateway.intake.domain.WriteModeMarker;
import io.github.skyglass.ddc.ddd.ApplicationService;

/**
 * Resolves the route of a session's statement ({@code uc~statement-intake.statement-route-resolver~1}): the grammar
 * analyzes it, the configurations of the schemas it names are read, and the statement router decides.
 */
@ApplicationService
@Service
public class StatementRouteResolverUseCase {
    private final StatementGrammar grammar;
    private final SchemaConfigurations configurations;
    private final RouteCounter counter;
    private final StatementRouterDomainService router;

    StatementRouteResolverUseCase(final StatementGrammar grammar, final SchemaConfigurations configurations,
            final RouteCounter counter, @Value("${ddc.gateway.default-reference}") final String defaultReference) {
        this.grammar = grammar;
        this.configurations = configurations;
        this.counter = counter;
        this.router = new StatementRouterDomainService(defaultReference);
    }

    /**
     * @param sql           the statement
     * @param sessionSchema the session's schema, the first schema of its {@code search_path}
     * @return the route, or the refusal with its reason
     */
    @Transactional(readOnly = true)
    public RouteDecision resolve(final String sql, final String sessionSchema) {
        final StatementAnalysis analysis = this.grammar.analyze(sql);
        final SortedSet<String> schemas = this.router.schemasNamed(analysis, sessionSchema);
        final WriteMode mode = WriteModeMarker.read(sql).marker().map(WriteModeMarker::mode)
                .orElse(WriteMode.SYNCHRONOUS);
        final RouteDecision decision = this.router.route(analysis, sessionSchema, this.configurations.find(schemas),
                mode);
        this.counter.count(decision.route(), schemas);
        return decision;
    }
}
