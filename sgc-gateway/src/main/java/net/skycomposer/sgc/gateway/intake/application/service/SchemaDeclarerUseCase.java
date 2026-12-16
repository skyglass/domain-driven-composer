package net.skycomposer.sgc.gateway.intake.application.service;

import org.springframework.stereotype.Service;

import net.skycomposer.sgc.ddd.ApplicationService;
import net.skycomposer.sgc.gateway.intake.domain.GatewayStatement;
import net.skycomposer.sgc.gateway.intake.domain.Refusal;
import net.skycomposer.sgc.gateway.intake.domain.SchemaDeclarationDomainService;

/**
 * Answers a removed declaration statement ({@code uc~statement-intake.schema-declarer~1}, ADR-173): a schema needs no
 * declaration, so the statement is refused with a mitigation that says so, and nothing changes.
 */
@ApplicationService
@Service
public class SchemaDeclarerUseCase {
    private final SchemaDeclarationDomainService rules = new SchemaDeclarationDomainService();

    /**
     * @param statement a removed declaration statement
     * @return its refusal
     */
    // [impl -> dsn~schemas-declared-only-with-sql~1]
    public Refusal run(final GatewayStatement.Removed statement) {
        return this.rules.refuse(statement);
    }
}
