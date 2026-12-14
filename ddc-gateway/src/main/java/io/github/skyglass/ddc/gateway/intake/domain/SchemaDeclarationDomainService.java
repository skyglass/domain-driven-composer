package io.github.skyglass.ddc.gateway.intake.domain;

import java.util.Objects;
import java.util.Optional;

import org.jmolecules.ddd.annotation.Service;

import io.github.skyglass.ddc.errors.ErrorMessage;

/**
 * Decides what a gateway statement that declares a schema, or ends its declaration, does in a client session
 * (`dom~schema-declaration-domain-service~1`, ADR-173): the database decides who administers a schema, in the client's
 * own session; the gateway refuses what it cannot keep, such as a declaration inside a transaction, which the
 * configuration database cannot join.
 */
@Service
public final class SchemaDeclarationDomainService {
    private static final String NOT_SUPPORTED = "0A000";

    private final String database;

    /**
     * @param database the name of the gateway's database plugin, such as {@code postgresql}
     */
    public SchemaDeclarationDomainService(final String database) {
        this.database = Objects.requireNonNull(database, "database");
    }

    /**
     * @param statement a declaration, or the end of one
     * @param session   the client's session
     * @param facts     what the session told about itself and the schema
     * @param declared  whether the schema is declared now
     * @return what the statement does
     */
    // [impl -> dsn~schemas-declared-only-with-sql~1]
    public SchemaDeclarationDecision decide(final GatewayStatement statement, final ClientSession session,
            final SessionFacts facts, final boolean declared) {
        if (facts.inTransaction()) {
            return refused("25001", ErrorMessage.error("E-DDC-30")
                    .message("A gateway statement cannot run inside a transaction: the gateway's configuration cannot "
                            + "join it.")
                    .mitigation("End the transaction with COMMIT or ROLLBACK, and run the statement outside a "
                            + "transaction.")
                    .toString());
        }
        return switch (statement) {
            case final GatewayStatement.Declare declare -> declare(declare, session, facts, declared);
            case GatewayStatement.EndDeclaration(final String schema) -> end(schema, facts, declared);
            case final GatewayStatement.ListDeclarations _ -> throw new IllegalArgumentException(
                    "Listing the declarations declares nothing.");
        };
    }

    private SchemaDeclarationDecision declare(final GatewayStatement.Declare declare, final ClientSession session,
            final SessionFacts facts, final boolean declared) {
        final Optional<String> otherDatabase = declare.database().filter(name -> !name.equalsIgnoreCase(this.database));
        if (otherDatabase.isPresent()) {
            return refused(NOT_SUPPORTED, ErrorMessage.error("E-DDC-33")
                    .message("The gateway serves the database {{gateway}}, not {{database}}.", this.database,
                            otherDatabase.get())
                    .mitigation("Write USING {{gateway}}, or leave USING out.", this.database.toUpperCase(
                            java.util.Locale.ROOT))
                    .toString());
        }
        final Optional<String> otherReference = declare.reference()
                .filter(reference -> !reference.equals(session.reference()));
        if (otherReference.isPresent()) {
            return refused(NOT_SUPPORTED,
                    StatementRouterDomainService.otherReference(otherReference.get(), session.reference()));
        }
        final String schema = declare.schema();
        if (declared) {
            return refused("42710", ErrorMessage.error("E-DDC-31")
                    .message("The schema {{schema}} is declared already.", schema)
                    .mitigation("End its declaration with DROP GATEWAY SCHEMA first, or list the declarations with "
                            + "SHOW GATEWAY SCHEMAS.")
                    .toString());
        }
        if (facts.administers().filter(Boolean.FALSE::equals).isPresent()) {
            return notAdministered(schema, facts.role());
        }
        return new SchemaDeclarationDecision.Declare(
                new SchemaConfiguration(schema, SchemaMode.PASS_THROUGH, session.reference()),
                facts.administers().isEmpty(), facts.role());
    }

    private static SchemaDeclarationDecision end(final String schema, final SessionFacts facts,
            final boolean declared) {
        if (!declared) {
            return refused("3F000", ErrorMessage.error("E-DDC-32")
                    .message("The schema {{schema}} is not declared.", schema)
                    .mitigation("List the declarations with SHOW GATEWAY SCHEMAS.").toString());
        }
        if (facts.administers().filter(Boolean.FALSE::equals).isPresent()) {
            return notAdministered(schema, facts.role());
        }
        return new SchemaDeclarationDecision.End(schema, facts.role());
    }

    private static SchemaDeclarationDecision notAdministered(final String schema, final String role) {
        return refused("42501", ErrorMessage.error("E-DDC-29")
                .message("The role {{role}} neither owns the schema {{schema}} nor is a member of its owner role.",
                        role, schema)
                .mitigation("Ask the schema's owner or the DBA to declare it, or to grant you membership in the "
                        + "schema's owner role.")
                .toString());
    }

    private static SchemaDeclarationDecision refused(final String sqlState, final String message) {
        return new SchemaDeclarationDecision.Refused(new Refusal(sqlState, message));
    }
}
