package net.skycomposer.sgc.gateway.intake.domain;

import java.util.Comparator;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;

import org.jmolecules.ddd.annotation.Service;

import net.skycomposer.sgc.errors.ErrorMessage;

/**
 * Decides what a removed declaration statement gets, and what a client sees of the declarations and registrations
 * (`dom~schema-declaration-domain-service~1`, ADR-173): a schema needs no declaration, and a listing shows a client
 * only what its role may use on its own reference.
 */
@Service
public final class SchemaDeclarationDomainService {
    /**
     * @param removed a removed declaration statement
     * @return its refusal, inside a transaction or not
     */
    // [impl -> dsn~schemas-declared-only-with-sql~1]
    public Refusal refuse(final GatewayStatement.Removed removed) {
        return new Refusal("0A000", ErrorMessage.error("E-SGC-118")
                .message("{{statement}} was removed: a schema needs no declaration.", removed.statement())
                .mitigation("Ask the DBA to create the schema with its grants. The gateway passes every schema "
                        + "through, and registers it at its first asynchronous write.")
                .toString());
    }

    /**
     * @param declarations every declaration and registration
     * @param session      the client's session
     * @return the schemas whose privileges the client's session must be asked about: those of its reference, without
     *         the pass-through rows an older release left
     */
    public Set<String> candidates(final List<SchemaDeclaration> declarations, final ClientSession session) {
        return declarations.stream().map(SchemaDeclaration::configuration)
                .filter(configuration -> listable(configuration, session)).map(SchemaConfiguration::schema)
                .collect(Collectors.toUnmodifiableSet());
    }

    /**
     * @param declarations every declaration and registration
     * @param session      the client's session
     * @param facts        what the client's session told about itself and the candidates
     * @return what the client sees, or the refusal of a listing inside a transaction
     */
    // [impl -> dsn~schemas-declared-only-with-sql~1]
    public SchemaListing list(final List<SchemaDeclaration> declarations, final ClientSession session,
            final SessionFacts facts) {
        if (facts.inTransaction()) {
            return new SchemaListing.Refused(new Refusal("25001", ErrorMessage.error("E-SGC-30")
                    .message("A gateway statement cannot run inside a transaction: the gateway's configuration cannot "
                            + "join it.")
                    .mitigation("End the transaction with COMMIT or ROLLBACK, and run the statement outside a "
                            + "transaction.")
                    .toString()));
        }
        return new SchemaListing.Listed(declarations.stream()
                .filter(declaration -> listable(declaration.configuration(), session))
                .filter(declaration -> facts.usable().contains(declaration.configuration().schema()))
                .sorted(Comparator.comparing(declaration -> declaration.configuration().schema()))
                .map(declaration -> new ListedSchema(declaration.configuration(),
                        Optional.of(declaration.declaredBy()).filter(facts.role()::equals),
                        declaration.declaredAt()))
                .toList());
    }

    private static boolean listable(final SchemaConfiguration configuration, final ClientSession session) {
        return configuration.mode() != SchemaMode.PASS_THROUGH && configuration.reference().equals(session.reference());
    }
}
