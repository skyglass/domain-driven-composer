package io.github.skyglass.ddc.gateway.intake.internal.adapter.protocol;

import java.util.Arrays;
import java.util.List;
import java.util.Optional;

import io.github.skyglass.ddc.database.spi.ClientSessionAccess;
import io.github.skyglass.ddc.database.spi.ClientSessionFacts;
import io.github.skyglass.ddc.database.spi.GatewayAnswer;
import io.github.skyglass.ddc.gateway.intake.application.port.GatewayStatementParser;
import io.github.skyglass.ddc.gateway.intake.application.port.SessionAccess;
import io.github.skyglass.ddc.gateway.intake.application.service.SchemaDeclarerUseCase;
import io.github.skyglass.ddc.gateway.intake.application.service.SchemaListerUseCase;
import io.github.skyglass.ddc.gateway.intake.domain.ClientSession;
import io.github.skyglass.ddc.gateway.intake.domain.GatewayStatement;
import io.github.skyglass.ddc.gateway.intake.domain.Refusal;
import io.github.skyglass.ddc.gateway.intake.domain.SchemaDeclaration;
import io.github.skyglass.ddc.gateway.intake.domain.SessionFacts;

/**
 * Answers the gateway's own statements in a protocol session (ADR-66, ADR-173): it recognizes them with the gateway's
 * grammar, runs the use case of each, and turns its outcome into a database-neutral answer that the plugin writes in
 * its protocol.
 */
final class ProtocolGatewayStatements {
    static final List<String> COLUMNS = List.of("schema", "mode", "reference", "declared_by", "declared_at");

    private final GatewayStatementParser parser;
    private final SchemaDeclarerUseCase declarer;
    private final SchemaListerUseCase lister;

    ProtocolGatewayStatements(final GatewayStatementParser parser, final SchemaDeclarerUseCase declarer,
            final SchemaListerUseCase lister) {
        this.parser = parser;
        this.declarer = declarer;
        this.lister = lister;
    }

    Optional<List<String>> describe(final String statement) {
        if (!this.parser.mayBeGatewayStatement(statement)) {
            return Optional.empty();
        }
        return this.parser.parse(statement)
                .map(parsed -> parsed instanceof GatewayStatement.ListDeclarations ? COLUMNS : List.of());
    }

    Optional<GatewayAnswer> answer(final String statement, final ClientSession session,
            final ClientSessionAccess access) {
        return this.parser.parse(statement).map(parsed -> switch (parsed) {
            case final GatewayStatement.ListDeclarations _ -> rows(this.lister.list());
            case final GatewayStatement.Declare _ -> outcome(this.declarer.run(parsed, session, sessionAccess(access)),
                    "CREATE GATEWAY SCHEMA");
            case final GatewayStatement.EndDeclaration _ -> outcome(
                    this.declarer.run(parsed, session, sessionAccess(access)), "DROP GATEWAY SCHEMA");
        });
    }

    private static GatewayAnswer rows(final List<SchemaDeclaration> declarations) {
        return new GatewayAnswer.Rows(COLUMNS, declarations.stream()
                .map(declaration -> Arrays.asList(declaration.configuration().schema(),
                        declaration.configuration().mode().name(), declaration.configuration().reference(),
                        declaration.declaredBy(), declaration.declaredAt().toString()))
                .toList(), "SHOW");
    }

    private static GatewayAnswer outcome(final SchemaDeclarerUseCase.Outcome outcome, final String commandTag) {
        return switch (outcome) {
            case final SchemaDeclarerUseCase.Outcome.Refused refused -> new GatewayAnswer.Refused(
                    refused.refusal().sqlState(), refused.refusal().message());
            case SchemaDeclarerUseCase.Outcome.Declared _, SchemaDeclarerUseCase.Outcome.Ended _ ->
                new GatewayAnswer.Completed(commandTag);
        };
    }

    static SessionAccess sessionAccess(final ClientSessionAccess access) {
        return new SessionAccess() {
            @Override
            public SessionFacts facts(final String schema) {
                final ClientSessionFacts facts = access.facts(schema);
                return new SessionFacts(facts.role(), facts.inTransaction(), facts.administers());
            }

            @Override
            public Optional<Refusal> createSchema(final String schema) {
                return access.createSchema(schema).map(refused -> new Refusal(refused.sqlState(), refused.message()));
            }
        };
    }
}
