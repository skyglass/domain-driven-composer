package io.github.skyglass.ddc.gateway.intake.application.service;

import java.util.Optional;
import java.util.SortedSet;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import io.github.skyglass.ddc.database.spi.StatementAnalysis;
import io.github.skyglass.ddc.ddd.ApplicationService;
import io.github.skyglass.ddc.gateway.intake.application.port.RouteCounter;
import io.github.skyglass.ddc.gateway.intake.application.port.SchemaConfigurations;
import io.github.skyglass.ddc.gateway.intake.application.port.StatementGrammar;
import io.github.skyglass.ddc.gateway.intake.domain.ClientSession;
import io.github.skyglass.ddc.gateway.intake.domain.RouteDecision;
import io.github.skyglass.ddc.gateway.intake.domain.StatementRouterDomainService;

/**
 * Admits a client session's statement before the plugin passes it through unchanged
 * ({@code uc~statement-intake.statement-forwarder~1}): the statement router decides its route by the session's schema
 * and reference (ADR-177), and a route the gateway does not serve yet is refused.
 */
@ApplicationService
@Service
public class StatementForwarderUseCase {
    private final StatementGrammar grammar;
    private final SchemaConfigurations configurations;
    private final RouteCounter counter;
    private final StatementRouterDomainService router;

    StatementForwarderUseCase(final StatementGrammar grammar, final SchemaConfigurations configurations,
            final RouteCounter counter, @Value("${ddc.gateway.default-reference}") final String defaultReference) {
        this.grammar = grammar;
        this.configurations = configurations;
        this.counter = counter;
        this.router = new StatementRouterDomainService(defaultReference);
    }

    /**
     * @param sql     the statement as the client sent it
     * @param session the session that sends it
     * @return why the statement is refused, with its error code and mitigation; empty when it passes through
     */
    @Transactional(readOnly = true)
    public Optional<String> admit(final String sql, final ClientSession session) {
        final StatementAnalysis analysis = this.grammar.analyze(sql);
        final SortedSet<String> schemas = this.router.schemasNamed(analysis, session.schema());
        final RouteDecision decision = this.router.route(analysis, session, this.configurations.find(schemas));
        this.counter.count(decision.route(), schemas);
        return decision.refusal();
    }
}
