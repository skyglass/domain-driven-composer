package net.skycomposer.sgc.gateway.intake.application.service;

import java.util.List;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import net.skycomposer.sgc.ddd.ApplicationService;
import net.skycomposer.sgc.gateway.intake.application.port.SchemaConfigurations;
import net.skycomposer.sgc.gateway.intake.application.port.SessionAccess;
import net.skycomposer.sgc.gateway.intake.domain.ClientSession;
import net.skycomposer.sgc.gateway.intake.domain.SchemaDeclaration;
import net.skycomposer.sgc.gateway.intake.domain.SchemaDeclarationDomainService;
import net.skycomposer.sgc.gateway.intake.domain.SchemaListing;

/**
 * Lists the replicable declarations and the buffered registrations a client may see
 * ({@code uc~statement-intake.schema-lister~1}, ADR-173): those of its session's reference that its role may use, as
 * the database decides in the client's own session, so a client does not learn which other schemas exist.
 */
@ApplicationService
@Service
public class SchemaListerUseCase {
    private final SchemaConfigurations configurations;
    private final SchemaDeclarationDomainService rules = new SchemaDeclarationDomainService();

    /** @param configurations the declarations in the configuration database */
    public SchemaListerUseCase(final SchemaConfigurations configurations) {
        this.configurations = configurations;
    }

    /**
     * @param session the client's session
     * @param access  the client's own session on its reference
     * @return what the client sees, or why it may not list now
     */
    // [impl -> dsn~schemas-declared-only-with-sql~1]
    @Transactional(readOnly = true)
    public SchemaListing list(final ClientSession session, final SessionAccess access) {
        final List<SchemaDeclaration> declarations = this.configurations.all();
        return this.rules.list(declarations, session,
                access.facts(this.rules.candidates(declarations, session)));
    }
}
