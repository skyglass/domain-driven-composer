package io.github.skyglass.ddc.gateway.intake.application.service;

import java.util.Optional;
import java.util.SortedSet;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import io.github.skyglass.ddc.database.spi.GatewayAnswer;
import io.github.skyglass.ddc.database.spi.SessionSearchPath;
import io.github.skyglass.ddc.database.spi.StatementAnalysis;
import io.github.skyglass.ddc.database.spi.StatementKind;
import io.github.skyglass.ddc.database.spi.StatementTooComplexException;
import io.github.skyglass.ddc.ddd.ApplicationService;
import io.github.skyglass.ddc.gateway.IntakeChecks;
import io.github.skyglass.ddc.gateway.intake.application.port.RouteCounter;
import io.github.skyglass.ddc.gateway.intake.application.port.SchemaConfigurations;
import io.github.skyglass.ddc.gateway.intake.application.port.StatementGrammar;
import io.github.skyglass.ddc.gateway.intake.domain.ClientSession;
import io.github.skyglass.ddc.gateway.intake.domain.Route;
import io.github.skyglass.ddc.gateway.intake.domain.RouteDecision;
import io.github.skyglass.ddc.gateway.intake.domain.StatementRouterDomainService;

/**
 * Admits a client session's statement before the plugin passes it through unchanged
 * ({@code uc~statement-intake.statement-forwarder~1}): the statement router decides its route by the session's schema
 * and reference (ADR-177), and a route the gateway does not serve yet is refused. A write of a buffered schema passes the
 * intake checks first (ADR-208), and a statement nested too deeply is refused before it is parsed (ADR-207).
 */
@ApplicationService
@Service
public class StatementForwarderUseCase {
    private static final String NOT_SUPPORTED = "0A000";

    private final StatementGrammar grammar;
    private final SchemaConfigurations configurations;
    private final RouteCounter counter;
    private final StatementRouterDomainService router;
    private final IntakeChecks checks;

    StatementForwarderUseCase(final StatementGrammar grammar, final SchemaConfigurations configurations,
            final RouteCounter counter, final IntakeChecks checks,
            @Value("${ddc.gateway.default-reference}") final String defaultReference) {
        this.grammar = grammar;
        this.checks = checks;
        this.configurations = configurations;
        this.counter = counter;
        this.router = new StatementRouterDomainService(defaultReference);
    }

    /**
     * @param sql        the statement as the client sent it
     * @param session    the session that sends it
     * @param searchPath the session's search path, where an unqualified name is found
     * @return why the statement is refused, with its SQLSTATE, error code, and mitigation; empty when it passes through
     */
    // [impl -> dsn~statement-nesting-limit-before-parsing~1]
    @Transactional(readOnly = true)
    public Optional<GatewayAnswer.Refused> admit(final String sql, final ClientSession session,
            final SessionSearchPath searchPath) {
        final StatementAnalysis analysis;
        try {
            analysis = this.grammar.analyze(sql);
        } catch (final StatementTooComplexException tooComplex) {
            return Optional.of(this.checks.tooComplex(tooComplex));
        }
        final SortedSet<String> schemas = this.router.schemasNamed(analysis, session.schema());
        final RouteDecision decision = this.router.route(analysis, session, this.configurations.find(schemas));
        this.counter.count(decision.route(), schemas);
        if (analysis.kind() == StatementKind.DDL) {
            this.checks.structuresChanged(session.reference(), schemas);
        }
        if (decision.route() == Route.BUFFER) {
            final Optional<GatewayAnswer.Refused> refused = this.checks.refusal(
                    decision.reference().orElse(session.reference()), analysis, searchPath);
            if (refused.isPresent()) {
                return refused;
            }
        }
        return decision.refusal().map(refusal -> new GatewayAnswer.Refused(NOT_SUPPORTED, refusal));
    }
}
