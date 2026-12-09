package io.github.skyglass.ddc.gateway.intake.application.service;

import java.util.Optional;
import java.util.Set;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import io.github.skyglass.ddc.ddd.ApplicationService;
import io.github.skyglass.ddc.gateway.intake.application.port.SchemaConfigurations;
import io.github.skyglass.ddc.gateway.intake.application.port.SessionAccess;
import io.github.skyglass.ddc.gateway.intake.domain.ClientSession;
import io.github.skyglass.ddc.gateway.intake.domain.GatewayStatement;
import io.github.skyglass.ddc.gateway.intake.domain.Refusal;
import io.github.skyglass.ddc.gateway.intake.domain.SchemaDeclarationDecision;
import io.github.skyglass.ddc.gateway.intake.domain.SchemaDeclarationDomainService;
import io.github.skyglass.ddc.gateway.intake.domain.SessionFacts;

/**
 * Declares a schema, or ends its declaration, from a client's gateway statement in its own session
 * ({@code uc~statement-intake.schema-declarer~1}, ADR-173): it gathers the session's facts, lets the domain service
 * decide, creates a schema that does not exist yet in the client's session, so its grants decide, and records the
 * declaration with its audit row.
 */
@ApplicationService
@Service
public class SchemaDeclarerUseCase {
    private final SchemaConfigurations configurations;
    private final SchemaDeclarationDomainService rules;

    /**
     * @param configurations the declarations in the configuration database
     * @param database       the name of the gateway's database plugin
     */
    public SchemaDeclarerUseCase(final SchemaConfigurations configurations,
            @Value("${ddc.gateway.database}") final String database) {
        this.configurations = configurations;
        this.rules = new SchemaDeclarationDomainService(database);
    }

    /** What the client gets for a declaration, or for its end. */
    public sealed interface Outcome {
        /** @param schema the schema declared */
        record Declared(String schema) implements Outcome {
        }

        /** @param schema the schema whose declaration ended */
        record Ended(String schema) implements Outcome {
        }

        /** @param refusal why the statement was refused */
        record Refused(Refusal refusal) implements Outcome {
        }
    }

    /**
     * @param statement a declaration, or the end of one
     * @param session   the client's session
     * @param access    the client's own session on its reference
     * @return what the client gets
     */
    // [impl -> dsn~schemas-declared-only-with-sql~1]
    @Transactional
    public Outcome run(final GatewayStatement statement, final ClientSession session, final SessionAccess access) {
        final String schema = switch (statement) {
            case GatewayStatement.Declare(final String declared, _, _) -> declared;
            case GatewayStatement.EndDeclaration(final String ended) -> ended;
            case final GatewayStatement.ListDeclarations _ -> throw new IllegalArgumentException(
                    "Listing the declarations is the schema lister's.");
        };
        final boolean declared = !this.configurations.find(Set.of(schema)).isEmpty();
        final SessionFacts facts = access.facts(schema);
        return switch (this.rules.decide(statement, session, facts, declared)) {
            case SchemaDeclarationDecision.Refused(final Refusal refusal) -> new Outcome.Refused(refusal);
            case final SchemaDeclarationDecision.Declare declare -> declare(declare, access)
                    .orElseGet(() -> decideAgain(statement, session, facts, true));
            case SchemaDeclarationDecision.End(final String ended, final String endedBy) -> this.configurations
                    .end(ended, endedBy)
                    ? new Outcome.Ended(ended)
                    : decideAgain(statement, session, facts, false);
        };
    }

    private Optional<Outcome> declare(final SchemaDeclarationDecision.Declare declare, final SessionAccess access) {
        final String schema = declare.configuration().schema();
        if (declare.createFirst()) {
            final Optional<Refusal> refused = access.createSchema(schema);
            if (refused.isPresent()) {
                return Optional.of(new Outcome.Refused(refused.get()));
            }
        }
        return this.configurations.declare(declare.configuration(), declare.declaredBy())
                ? Optional.of(new Outcome.Declared(schema))
                : Optional.empty();
    }

    /** Another gateway instance declared the schema, or ended its declaration, first: decide again on what it did. */
    private Outcome decideAgain(final GatewayStatement statement, final ClientSession session,
            final SessionFacts facts, final boolean declared) {
        return switch (this.rules.decide(statement, session, facts, declared)) {
            case SchemaDeclarationDecision.Refused(final Refusal refusal) -> new Outcome.Refused(refusal);
            default -> throw new IllegalStateException("The declaration of " + statement + " changed twice.");
        };
    }
}
