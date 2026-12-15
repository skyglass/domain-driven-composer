package net.skycomposer.sgc.gateway.intake.application.service;

import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.SortedSet;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import net.skycomposer.sgc.database.spi.ClientStatement;
import net.skycomposer.sgc.database.spi.GatewayAnswer;
import net.skycomposer.sgc.database.spi.SessionSearchPath;
import net.skycomposer.sgc.database.spi.StatementAnalysis;
import net.skycomposer.sgc.database.spi.StatementKind;
import net.skycomposer.sgc.database.spi.StatementTooComplexException;
import net.skycomposer.sgc.ddd.ApplicationService;
import net.skycomposer.sgc.errors.ErrorMessage;
import net.skycomposer.sgc.gateway.AsynchronousWrites;
import net.skycomposer.sgc.gateway.IntakeChecks;
import net.skycomposer.sgc.gateway.intake.application.port.RouteCounter;
import net.skycomposer.sgc.gateway.intake.application.port.SchemaConfigurations;
import net.skycomposer.sgc.gateway.intake.application.port.StatementGrammar;
import net.skycomposer.sgc.gateway.intake.domain.ClientSession;
import net.skycomposer.sgc.gateway.intake.domain.Route;
import net.skycomposer.sgc.gateway.intake.domain.RouteDecision;
import net.skycomposer.sgc.gateway.intake.domain.SchemaConfiguration;
import net.skycomposer.sgc.gateway.intake.domain.SchemaMode;
import net.skycomposer.sgc.gateway.intake.domain.StatementRouterDomainService;
import net.skycomposer.sgc.gateway.intake.domain.WriteMode;
import net.skycomposer.sgc.gateway.intake.domain.WriteModeMarker;

/**
 * Admits a client session's statement before the plugin passes it through unchanged
 * ({@code uc~statement-intake.statement-forwarder~1}): the statement router decides its route by the session's schema
 * and reference (ADR-177), and a route the gateway does not serve yet is refused. A write of a buffered schema passes the
 * intake checks first (ADR-208) and is deferred until it runs, when the gateway takes it into the write log (ADR-149);
 * a statement nested too deeply is refused before it is parsed (ADR-207).
 */
@ApplicationService
@Service
public class StatementForwarderUseCase {
    private static final String NOT_SUPPORTED = "0A000";
    private static final String REGISTRAR = "gateway";

    private final StatementGrammar grammar;
    private final SchemaConfigurations configurations;
    private final RouteCounter counter;
    private final StatementRouterDomainService router;
    private final IntakeChecks checks;
    private final AsynchronousWrites writes;

    StatementForwarderUseCase(final StatementGrammar grammar, final SchemaConfigurations configurations,
            final RouteCounter counter, final IntakeChecks checks, final AsynchronousWrites writes,
            @Value("${sgc.gateway.default-reference}") final String defaultReference) {
        this.grammar = grammar;
        this.checks = checks;
        this.writes = writes;
        this.configurations = configurations;
        this.counter = counter;
        this.router = new StatementRouterDomainService(defaultReference);
    }

    /**
     * @param sql        the statement as the client sent it
     * @param session    the session that sends it
     * @param searchPath the session's search path, where an unqualified name is found
     * @return why the statement is refused, with its SQLSTATE, error code, and mitigation; {@link GatewayAnswer.Deferred}
     *         for an asynchronous write the gateway buffers when it runs; empty when it passes through
     */
    // [impl -> dsn~statement-nesting-limit-before-parsing~1]
    @Transactional
    public Optional<GatewayAnswer> admit(final String sql, final ClientSession session,
            final SessionSearchPath searchPath) {
        final WriteModeMarker.Reading marker = WriteModeMarker.read(sql);
        if (marker.refusal().isPresent()) {
            return Optional.of(new GatewayAnswer.Refused(WriteModeMarker.UNREADABLE, marker.refusal().get()));
        }
        final WriteMode mode = marker.marker().map(WriteModeMarker::mode).orElse(WriteMode.SYNCHRONOUS);
        final StatementAnalysis analysis;
        try {
            analysis = this.grammar.analyze(sql);
        } catch (final StatementTooComplexException tooComplex) {
            return Optional.of(this.checks.tooComplex(tooComplex));
        }
        final SortedSet<String> schemas = this.router.schemasNamed(analysis, session.schema());
        final Map<String, SchemaConfiguration> configured = this.configurations.find(schemas);
        final RouteDecision decision = this.router.route(analysis, session, configured, mode);
        this.counter.count(decision.route(), schemas);
        if (analysis.kind() == StatementKind.DDL) {
            this.checks.structuresChanged(session.reference(), schemas);
        }
        if (decision.route() == Route.BUFFER) {
            final String reference = decision.reference().orElse(session.reference());
            final Optional<GatewayAnswer.Refused> refused = register(reference, schemas, configured)
                    .or(() -> this.checks.refusal(reference, analysis, searchPath));
            return Optional.of(refused.isPresent() ? refused.get() : new GatewayAnswer.Deferred());
        }
        return decision.refusal().map(refusal -> new GatewayAnswer.Refused(NOT_SUPPORTED, refusal));
    }

    /**
     * Takes a deferred asynchronous write, bound, into its schema's write log as a transaction of its own (ADR-149).
     * It holds no transaction of the configuration database while the write log answers.
     *
     * @param statement  the statement, bound, which {@link #admit} deferred
     * @param session    the session that runs it
     * @param searchPath the session's search path, where the apply finds an unqualified name
     * @return the write log's acceptance, or why the write is refused
     */
    // [impl -> dsn~buffered-asynchronous-writes~1]
    public GatewayAnswer buffer(final ClientStatement statement, final ClientSession session,
            final SessionSearchPath searchPath) {
        final String sql = statement.sql();
        final Optional<WriteModeMarker> marker = WriteModeMarker.read(sql).marker();
        final StatementAnalysis analysis;
        try {
            analysis = this.grammar.analyze(sql);
        } catch (final StatementTooComplexException tooComplex) {
            return this.checks.tooComplex(tooComplex);
        }
        final SortedSet<String> schemas = this.router.schemasNamed(analysis, session.schema());
        final RouteDecision decision = this.router.route(analysis, session, this.configurations.find(schemas),
                marker.map(WriteModeMarker::mode).orElse(WriteMode.SYNCHRONOUS));
        if (decision.route() != Route.BUFFER || marker.isEmpty()) {
            return new GatewayAnswer.Refused(NOT_SUPPORTED, ErrorMessage.error("E-SGC-108")
                    .message("The route of the prepared asynchronous write changed since it was prepared.")
                    .mitigation("Prepare the statement again.").toString());
        }
        final String reference = decision.reference().orElse(session.reference());
        if (statement.inTransaction()) {
            return new GatewayAnswer.Refused(NOT_SUPPORTED, StatementRouterDomainService.notAvailableYet(Route.BUFFER,
                    schemas.first(), reference, "buffer-asynchronous-writes-of-a-schema-in-the-gateway").refusal()
                    .orElseThrow());
        }
        return this.writes.append(new AsynchronousWrites.AsynchronousWrite(reference, schemas.first(), sql,
                statement.parameters().orElse(List.of()), marker.get().idempotencyKey(), searchPath));
    }

    /**
     * Registers each schema of an asynchronous write that the gateway has not buffered before, once it may take
     * asynchronous writes; a registration that another instance made first counts as made (ADR-149).
     */
    private Optional<GatewayAnswer.Refused> register(final String reference, final Set<String> schemas,
            final Map<String, SchemaConfiguration> configured) {
        for (final String schema : schemas) {
            if (!configured.containsKey(schema)) {
                final Optional<GatewayAnswer.Refused> refused = this.checks.registrationRefusal(reference, schema);
                if (refused.isPresent()) {
                    return refused;
                }
                this.configurations.declare(new SchemaConfiguration(schema, SchemaMode.BUFFERED, reference), REGISTRAR);
            }
        }
        return Optional.empty();
    }
}
